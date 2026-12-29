package com.accesspilot.incident;

import com.accesspilot.catalog.RoleConflictRuleRepository;
import com.accesspilot.copilot.PolicyAgentService.Citation;
import com.accesspilot.copilot.agents.GuardrailAgent;
import com.accesspilot.copilot.agents.KnowledgeBaseAgent;
import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserPrincipal;
import com.accesspilot.incident.SecurityIncident.IncidentCategory;
import com.accesspilot.incident.SecurityIncident.IncidentStatus;
import com.accesspilot.policy.PolicyDocument;
import com.accesspilot.policy.PolicyDocumentRepository;
import com.accesspilot.policy.PolicyStatus;
import com.accesspilot.request.AccessRequest;
import com.accesspilot.request.AccessRequestRepository;
import com.accesspilot.request.RequestStatus;
import com.accesspilot.risk.RiskBand;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/**
 * Read-only advisory AI analyzer for security incidents and role-tailored briefings.
 * Strictly follows AGENTS.md:
 * - Untrusted incident text is scanned by GuardrailAgent (PII redaction + prompt-injection defense).
 * - All policy citations are verified server-side via KnowledgeBaseAgent.
 * - Zero auto-grant/auto-revoke provisioning actions; humans own final decisions.
 */
@Service
public class IncidentAiAnalyzerService {

    public record IncidentAnalysis(
            int riskScore,
            String recommendedSeverity,
            String suggestedCategory,
            String summary,
            String rootCauseHypothesis,
            List<String> indicators,
            List<String> recommendedActions,
            List<Citation> citations,
            boolean injectionDetected,
            List<String> injectionPatterns,
            boolean piiRedacted,
            List<String> piiCategories,
            Map<String, Object> relatedSignals,
            long latencyMs,
            Instant analyzedAt
    ) {}

    public record RoleBrief(
            String role,
            String headline,
            String summary,
            List<String> priorities,
            List<Map<String, String>> quickActions,
            Map<String, Object> signals,
            Instant generatedAt
    ) {}

    private final GuardrailAgent guardrailAgent;
    private final KnowledgeBaseAgent knowledgeBaseAgent;
    private final AccessRequestRepository requestRepository;
    private final SecurityIncidentRepository incidentRepository;
    private final RoleConflictRuleRepository conflictRuleRepository;
    private final PolicyDocumentRepository policyDocumentRepository;

    public IncidentAiAnalyzerService(GuardrailAgent guardrailAgent,
                                     KnowledgeBaseAgent knowledgeBaseAgent,
                                     AccessRequestRepository requestRepository,
                                     SecurityIncidentRepository incidentRepository,
                                     RoleConflictRuleRepository conflictRuleRepository,
                                     PolicyDocumentRepository policyDocumentRepository) {
        this.guardrailAgent = guardrailAgent;
        this.knowledgeBaseAgent = knowledgeBaseAgent;
        this.requestRepository = requestRepository;
        this.incidentRepository = incidentRepository;
        this.conflictRuleRepository = conflictRuleRepository;
        this.policyDocumentRepository = policyDocumentRepository;
    }

    public IncidentAnalysis analyze(UUID tenantId, String title, String description,
                                    IncidentCategory explicitCategory, RiskBand explicitSeverity) {
        long start = System.currentTimeMillis();
        String combined = ((title != null ? title : "") + "\n" + (description != null ? description : "")).trim();
        var guard = guardrailAgent.inspect(combined);
        String safeLower = guard.sanitizedText().toLowerCase(Locale.ROOT);

        // Deterministic category & indicator detection
        List<String> indicators = new ArrayList<>();
        int score = 20;
        IncidentCategory inferredCategory = explicitCategory != null ? explicitCategory : IncidentCategory.SUSPICIOUS_ACTIVITY;

        if (guard.injectionDetected()) {
            score += 38;
            indicators.add("Prompt-injection pattern detected in incident payload");
            if (explicitCategory == null) inferredCategory = IncidentCategory.PROMPT_INJECTION;
        }
        if (containsAny(safeLower, "unauthorized", "bypass", "without approval", "unapproved", "brute force", "failed login", "credential")) {
            score += 24;
            indicators.add("Unauthorized access or authentication anomaly keywords");
            if (explicitCategory == null) inferredCategory = IncidentCategory.UNAUTHORIZED_ACCESS;
        }
        if (containsAny(safeLower, "sod", "segregation", "conflict", "self-approval", "self approval", "dual control")) {
            score += 22;
            indicators.add("Segregation-of-duties or self-approval conflict signal");
            if (explicitCategory == null) inferredCategory = IncidentCategory.SOD_VIOLATION;
        }
        if (containsAny(safeLower, "admin", "root", "superuser", "production", "prod", "exfiltrat", "privilege", "escalation")) {
            score += 18;
            indicators.add("High-privilege or production-scope impact indicators");
            if (explicitCategory == null) inferredCategory = IncidentCategory.EXCESSIVE_PRIVILEGE;
        }
        if (containsAny(safeLower, "breach", "leak", "token", "secret", "api key", "password", "exposed", "violation")) {
            score += 18;
            indicators.add("Potential secret exposure or policy breach indicator");
            if (explicitCategory == null) inferredCategory = IncidentCategory.POLICY_BREACH;
        }
        if (guard.piiRedacted()) {
            score += 8;
            indicators.add("Sensitive PII/secret redacted prior to analysis: " + String.join(", ", guard.piiCategories()));
        }

        // Tenant-scoped contextual signals (read-only)
        List<AccessRequest> tenantReqs = requestRepository.findByTenantIdOrderByCreatedAtDesc(tenantId);
        long highRiskPending = tenantReqs.stream()
                .filter(r -> (r.getStatus() == RequestStatus.PENDING_MANAGER || r.getStatus() == RequestStatus.PENDING_SECURITY)
                        && (r.getRiskBand() == RiskBand.HIGH || r.getRiskBand() == RiskBand.CRITICAL))
                .count();
        long recentInjections = tenantReqs.stream().filter(AccessRequest::isInjectionDetected).count();
        long openIncidents = incidentRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .filter(i -> i.getStatus() == IncidentStatus.OPEN || i.getStatus() == IncidentStatus.INVESTIGATING)
                .count();

        if (recentInjections > 0 && inferredCategory == IncidentCategory.PROMPT_INJECTION) {
            score += 8;
            indicators.add(recentInjections + " access request(s) in this tenant also triggered injection guardrails");
        }
        score = Math.min(100, Math.max(10, score));

        RiskBand computedBand = score >= 80 ? RiskBand.CRITICAL
                : score >= 60 ? RiskBand.HIGH
                : score >= 35 ? RiskBand.MEDIUM
                : RiskBand.LOW;

        // Respect explicit higher severity as deterministic floor
        if (explicitSeverity != null && explicitSeverity.ordinal() > computedBand.ordinal()) {
            computedBand = explicitSeverity;
            score = Math.max(score, switch (explicitSeverity) {
                case CRITICAL -> 85;
                case HIGH -> 65;
                case MEDIUM -> 40;
                case LOW -> 20;
            });
        }

        String kbQuery = inferredCategory.name().replace('_', ' ') + " " + guard.sanitizedText()
                + " incident response escalation segregation of duties approval";
        var kb = knowledgeBaseAgent.retrieveAndVerify(tenantId, kbQuery, null,
                inferredCategory.name(), "INCIDENT");

        String rootCause = switch (inferredCategory) {
            case PROMPT_INJECTION -> "Untrusted input appears to contain instructions attempting to override policy or approval guardrails.";
            case SOD_VIOLATION -> "Conflicting entitlements or bypassed dual-control review may allow one identity to initiate and approve sensitive actions.";
            case UNAUTHORIZED_ACCESS -> "Access attempt or entitlement usage occurred outside documented approval workflows or expected authentication norms.";
            case EXCESSIVE_PRIVILEGE -> "Identity may hold broader or longer-lived privileged access than required under least-privilege policy.";
            case POLICY_BREACH -> "Activity indicates possible violation of data handling, credential hygiene, or access governance policy.";
            case SUSPICIOUS_ACTIVITY -> "Anomalous signal reported requiring human verification against access requests and audit events.";
        };

        List<String> actions = new ArrayList<>();
        switch (computedBand) {
            case CRITICAL -> {
                actions.add("Assign immediately to SECURITY_REVIEWER and set status to INVESTIGATING.");
                actions.add("Pause or hold any related pending HIGH/CRITICAL access requests pending human review.");
                actions.add("Review Audit Log entries for correlated events and verify active entitlements manually.");
            }
            case HIGH -> {
                actions.add("Escalate to Security Reviewer for triage within SLA.");
                actions.add("Cross-check related access requests, SoD conflict rules, and recent approval decisions.");
            }
            case MEDIUM -> {
                actions.add("Validate context with the reporter and manager before adjusting permissions.");
                actions.add("Confirm supporting ticket reference and least-privilege duration.");
            }
            case LOW -> {
                actions.add("Document findings and monitor for repeat occurrences.");
            }
        }
        if (guard.piiRedacted()) {
            actions.add("Ensure raw secrets/PII are rotated or removed from source systems (redacted safely here).");
        }
        if (guard.injectionDetected()) {
            actions.add("Keep AI output strictly advisory; rely on deterministic rules and human verification.");
        }
        actions.add("Record final resolution rationale in the audit trail (no automated provisioning executed).");

        String summary = String.format(
                "AI advisory assessed this %s incident as %s risk (score %d/100). %s Verified %d policy citation(s) from the active tenant knowledge base.",
                inferredCategory.name().replace('_', ' ').toLowerCase(Locale.ROOT),
                computedBand.name(),
                score,
                indicators.isEmpty() ? "No elevated deterministic threat signatures were triggered." : indicators.get(0) + ".",
                kb.verifiedCitations().size()
        );

        Map<String, Object> relatedSignals = new LinkedHashMap<>();
        relatedSignals.put("highRiskPendingRequests", highRiskPending);
        relatedSignals.put("tenantInjectionBlocks", recentInjections);
        relatedSignals.put("openIncidents", openIncidents);

        return new IncidentAnalysis(
                score,
                computedBand.name(),
                inferredCategory.name(),
                summary,
                rootCause,
                indicators,
                actions,
                kb.verifiedCitations(),
                guard.injectionDetected(),
                guard.injectionPatterns(),
                guard.piiRedacted(),
                guard.piiCategories(),
                relatedSignals,
                System.currentTimeMillis() - start,
                Instant.now()
        );
    }

    public RoleBrief buildRoleBrief(UserPrincipal p) {
        UUID t = p.tenantId();
        boolean isEmployee = p.role() == Role.EMPLOYEE;

        List<AccessRequest> reqs = isEmployee
                ? requestRepository.findByTenantIdAndRequesterIdOrderByCreatedAtDesc(t, p.userId())
                : requestRepository.findByTenantIdOrderByCreatedAtDesc(t);
        List<SecurityIncident> incidents = isEmployee
                ? incidentRepository.findByTenantIdAndReporterIdOrderByCreatedAtDesc(t, p.userId())
                : incidentRepository.findByTenantIdOrderByCreatedAtDesc(t);

        long pending = reqs.stream().filter(r -> r.getStatus() == RequestStatus.PENDING_MANAGER || r.getStatus() == RequestStatus.PENDING_SECURITY).count();
        long pendingSecurity = reqs.stream().filter(r -> r.getStatus() == RequestStatus.PENDING_SECURITY).count();
        long pendingManager = reqs.stream().filter(r -> r.getStatus() == RequestStatus.PENDING_MANAGER).count();
        long highRisk = reqs.stream().filter(r -> r.getRiskBand() == RiskBand.HIGH || r.getRiskBand() == RiskBand.CRITICAL).count();
        long injections = reqs.stream().filter(AccessRequest::isInjectionDetected).count();
        long openInc = incidents.stream().filter(i -> i.getStatus() == IncidentStatus.OPEN || i.getStatus() == IncidentStatus.INVESTIGATING).count();
        long critInc = incidents.stream().filter(i -> (i.getStatus() == IncidentStatus.OPEN || i.getStatus() == IncidentStatus.INVESTIGATING)
                && (i.getSeverity() == RiskBand.CRITICAL || i.getSeverity() == RiskBand.HIGH)).count();

        List<PolicyDocument> docs = policyDocumentRepository.findByTenantIdOrderByCreatedAtDesc(t);
        long activePolicies = docs.stream().filter(d -> d.getStatus() == PolicyStatus.ACTIVE).count();
        int flaggedChunks = docs.stream().mapToInt(PolicyDocument::getFlaggedChunks).sum();
        int sodRules = conflictRuleRepository.findByTenantIdAndEnabledTrue(t).size();

        List<String> priorities = new ArrayList<>();
        List<Map<String, String>> quickActions = new ArrayList<>();
        Map<String, Object> signals = new LinkedHashMap<>();
        String headline = "Workspace Brief";
        String summary = "";

        switch (p.role()) {
            case EMPLOYEE -> {
                headline = "Personal Access Assistant";
                summary = String.format("You have %d pending access request(s) and %d open security report(s). Include a ticket reference and short duration for faster approvals.", pending, openInc);
                priorities.add(pending > 0 ? "Track your " + pending + " pending request(s) for reviewer feedback." : "No pending requests waiting on approval.");
                priorities.add("Report suspicious access or unexpected prompts via Raise Incident.");
                priorities.add("Search active policies before requesting privileged roles.");
                quickActions.add(Map.of("label", "New Access Request", "action", "NEW_REQUEST"));
                quickActions.add(Map.of("label", "Raise Security Issue", "action", "NEW_INCIDENT"));
                quickActions.add(Map.of("label", "Browse Policies", "tab", "policies"));
                signals.put("pending", pending);
                signals.put("openIncidents", openInc);
            }
            case MANAGER -> {
                headline = "Manager Approval Briefing";
                summary = String.format("%d request(s) are pending manager review and %d incident(s) are active in the workspace. Self-approval is blocked server-side.", pendingManager, openInc);
                priorities.add(pendingManager > 0 ? "Review " + pendingManager + " standard access request(s) awaiting manager decision." : "Manager approval queue is clear.");
                priorities.add("Escalate any unusual privilege requests or SoD conflicts to Security Reviewer.");
                priorities.add("Use the voice assistant to summarize pending items hands-free.");
                quickActions.add(Map.of("label", "Open Approvals", "tab", "requests"));
                quickActions.add(Map.of("label", "Review Incidents", "tab", "incidents"));
                signals.put("pendingManager", pendingManager);
                signals.put("openIncidents", openInc);
                signals.put("highRisk", highRisk);
            }
            case SECURITY_REVIEWER -> {
                headline = "Security Operations Command Brief";
                summary = String.format("%d security-escalated request(s), %d guardrail injection block(s), and %d high/critical open incident(s) require oversight.", pendingSecurity, injections, critInc);
                priorities.add(critInc > 0 ? "Triage " + critInc + " high/critical open incident(s) immediately." : "No high/critical open incidents.");
                priorities.add(pendingSecurity > 0 ? "Complete dual-control review on " + pendingSecurity + " escalated request(s)." : "Security approval queue is clear.");
                priorities.add(injections > 0 ? "Inspect " + injections + " prompt-injection attempt(s) flagged by guardrails." : "Zero prompt-injection blocks detected.");
                quickActions.add(Map.of("label", "Incident Analyzer", "tab", "incidents"));
                quickActions.add(Map.of("label", "High-Risk Queue", "tab", "requests"));
                quickActions.add(Map.of("label", "Run AI Eval", "tab", "governance"));
                signals.put("pendingSecurity", pendingSecurity);
                signals.put("injectionsBlocked", injections);
                signals.put("criticalOpenIncidents", critInc);
            }
            case POLICY_ADMIN -> {
                headline = "Governance & Policy Health Brief";
                summary = String.format("%d active polic(ies) and %d active SoD rule(s) govern this tenant. %d flagged policy chunk(s) neutralized.", activePolicies, sodRules, flaggedChunks);
                priorities.add(flaggedChunks > 0 ? "Review " + flaggedChunks + " flagged policy chunk(s) for untrusted directives." : "Knowledge base hygiene is clean.");
                priorities.add("Maintain least-privilege role durations and SoD conflict rules.");
                priorities.add(openInc > 0 ? "Monitor " + openInc + " open incident(s) for policy update opportunities." : "No open incidents requiring policy updates.");
                quickActions.add(Map.of("label", "Manage Policies", "tab", "policies"));
                quickActions.add(Map.of("label", "Catalog & SoD Rules", "tab", "catalog"));
                quickActions.add(Map.of("label", "Open Incidents", "tab", "incidents"));
                signals.put("activePolicies", activePolicies);
                signals.put("sodRules", sodRules);
                signals.put("flaggedChunks", flaggedChunks);
            }
            case AUDITOR -> {
                headline = "Compliance & Audit Readiness Brief";
                summary = String.format("Tracking %d total access request(s), %d active polic(ies), and %d open incident(s) with immutable correlation-ID logging.", reqs.size(), activePolicies, openInc);
                priorities.add("Export CSV evidence packages from Audit Log and Access Requests.");
                priorities.add(critInc > 0 ? "Verify handling SLA on " + critInc + " high/critical incident(s)." : "No unresolved critical incidents.");
                priorities.add("Run deterministic Controls & Evaluation suite for compliance attestation.");
                quickActions.add(Map.of("label", "Audit Log", "tab", "audit"));
                quickActions.add(Map.of("label", "Incident Register", "tab", "incidents"));
                quickActions.add(Map.of("label", "Controls & Eval", "tab", "governance"));
                signals.put("totalRequests", reqs.size());
                signals.put("activePolicies", activePolicies);
                signals.put("openIncidents", openInc);
            }
            case PLATFORM_OWNER -> {
                headline = "Platform Owner Governance Brief";
                summary = String.format("Overseeing %d access request(s), %d active polic(ies), and %d open incident(s). Review pending account registrations in Account Approvals.", reqs.size(), activePolicies, openInc);
                priorities.add("Review pending account registrations and assign least-privilege final roles.");
                priorities.add(critInc > 0 ? "Monitor " + critInc + " high/critical open incident(s)." : "No critical open incidents.");
                priorities.add("Audit administrative role changes and suspended accounts.");
                quickActions.add(Map.of("label", "Account Approvals", "tab", "admin-accounts"));
                quickActions.add(Map.of("label", "Audit Log", "tab", "audit"));
                quickActions.add(Map.of("label", "Incidents & AI", "tab", "incidents"));
                signals.put("totalRequests", reqs.size());
                signals.put("activePolicies", activePolicies);
                signals.put("openIncidents", openInc);
            }
        }

        return new RoleBrief(p.role().name(), headline, summary, priorities, quickActions, signals, Instant.now());
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }
}
