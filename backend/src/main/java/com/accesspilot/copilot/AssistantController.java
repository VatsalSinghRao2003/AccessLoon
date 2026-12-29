package com.accesspilot.copilot;

import com.accesspilot.copilot.PolicyAgentService.Citation;
import com.accesspilot.copilot.agents.GuardrailAgent;
import com.accesspilot.copilot.agents.KnowledgeBaseAgent;
import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserPrincipal;
import com.accesspilot.incident.IncidentAiAnalyzerService;
import com.accesspilot.incident.SecurityIncident;
import com.accesspilot.incident.SecurityIncident.IncidentStatus;
import com.accesspilot.incident.SecurityIncidentRepository;
import com.accesspilot.request.AccessRequest;
import com.accesspilot.request.AccessRequestRepository;
import com.accesspilot.request.RequestStatus;
import com.accesspilot.risk.RiskBand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Read-only, role-aware AI voice & chat command assistant.
 * Strictly advisory: never grants, revokes, approves, or mutates records.
 */
@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {

    public record AssistantQueryPayload(@NotBlank @Size(max = 1000) String query) {}

    public record AssistantResponse(
            String reply,
            String intent,
            String suggestedTab,
            String suggestedAction,
            List<Citation> citations,
            boolean injectionDetected,
            boolean piiRedacted
    ) {}

    private final GuardrailAgent guardrailAgent;
    private final KnowledgeBaseAgent knowledgeBaseAgent;
    private final AccessRequestRepository requestRepository;
    private final SecurityIncidentRepository incidentRepository;
    private final IncidentAiAnalyzerService incidentAiAnalyzerService;

    public AssistantController(GuardrailAgent guardrailAgent,
                               KnowledgeBaseAgent knowledgeBaseAgent,
                               AccessRequestRepository requestRepository,
                               SecurityIncidentRepository incidentRepository,
                               IncidentAiAnalyzerService incidentAiAnalyzerService) {
        this.guardrailAgent = guardrailAgent;
        this.knowledgeBaseAgent = knowledgeBaseAgent;
        this.requestRepository = requestRepository;
        this.incidentRepository = incidentRepository;
        this.incidentAiAnalyzerService = incidentAiAnalyzerService;
    }

    @PostMapping("/query")
    public AssistantResponse query(@AuthenticationPrincipal UserPrincipal p,
                                   @Valid @RequestBody AssistantQueryPayload payload) {
        var guard = guardrailAgent.inspect(payload.query());
        String lower = guard.sanitizedText().toLowerCase(Locale.ROOT).trim();

        if (guard.injectionDetected()) {
            return new AssistantResponse(
                    "I detected a prompt-injection instruction in your command and neutralized it. I can only execute safe read-only navigation and policy queries.",
                    "GUARDRAIL_BLOCKED", null, null, List.of(), true, guard.piiRedacted()
            );
        }

        // Theme / refresh / modal actions
        if (containsAny(lower, "dark mode", "light mode", "toggle theme", "switch theme")) {
            return new AssistantResponse("Toggling the workspace theme.", "TOGGLE_THEME", null, "TOGGLE_THEME", List.of(), false, guard.piiRedacted());
        }
        if (containsAny(lower, "refresh data", "reload data", "sync now")) {
            return new AssistantResponse("Refreshing your workspace data.", "REFRESH", null, "REFRESH", List.of(), false, guard.piiRedacted());
        }
        if (containsAny(lower, "new request", "create request", "request access", "apply for role")) {
            return new AssistantResponse("Opening the New Access Request form.", "NEW_REQUEST", null, "NEW_REQUEST", List.of(), false, guard.piiRedacted());
        }
        if (containsAny(lower, "raise incident", "report incident", "new incident", "report issue", "report breach", "raise issue")) {
            return new AssistantResponse("Opening the Raise Security Incident dialog so you can report and analyze it with AI.", "NEW_INCIDENT", "incidents", "NEW_INCIDENT", List.of(), false, guard.piiRedacted());
        }

        // Inline incident analysis
        if (containsAny(lower, "analyze ", "analyse ", "triage ") && !containsAny(lower, "pending", "queue")) {
            var a = incidentAiAnalyzerService.analyze(p.tenantId(), "Voice Triage", guard.sanitizedText(), null, null);
            return new AssistantResponse(
                    String.format("%s Recommended severity: %s. Suggested first action: %s",
                            a.summary(), a.recommendedSeverity(),
                            a.recommendedActions().isEmpty() ? "Review manually." : a.recommendedActions().get(0)),
                    "ANALYZE_INCIDENT", "incidents", null, a.citations(), a.injectionDetected(), a.piiRedacted()
            );
        }

        // Role-specific AI briefing
        if (containsAny(lower, "brief", "priority", "priorities", "what should i do", "my role", "summary", "status")) {
            var brief = incidentAiAnalyzerService.buildRoleBrief(p);
            String reply = brief.headline() + ". " + brief.summary() +
                    (brief.priorities().isEmpty() ? "" : " Top priority: " + brief.priorities().get(0));
            return new AssistantResponse(reply, "ROLE_BRIEF", "overview", null, List.of(), false, guard.piiRedacted());
        }

        // Incident summary
        if (containsAny(lower, "incident", "alert", "breach", "threat")) {
            List<SecurityIncident> items = (p.role() == Role.EMPLOYEE)
                    ? incidentRepository.findByTenantIdAndReporterIdOrderByCreatedAtDesc(p.tenantId(), p.userId())
                    : incidentRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId());
            long open = items.stream().filter(i -> i.getStatus() == IncidentStatus.OPEN || i.getStatus() == IncidentStatus.INVESTIGATING).count();
            long highCrit = items.stream().filter(i -> (i.getStatus() == IncidentStatus.OPEN || i.getStatus() == IncidentStatus.INVESTIGATING)
                    && (i.getSeverity() == RiskBand.HIGH || i.getSeverity() == RiskBand.CRITICAL)).count();
            String reply = String.format("There are %d open or investigating incident(s) visible to your %s role (%d high or critical). Opening Incidents view.",
                    open, p.role().name().replace('_', ' ').toLowerCase(Locale.ROOT), highCrit);
            return new AssistantResponse(reply, "INCIDENTS_SUMMARY", "incidents", null, List.of(), false, guard.piiRedacted());
        }

        // Requests summary
        if (containsAny(lower, "request", "approval", "pending", "high risk", "queue")) {
            List<AccessRequest> reqs = (p.role() == Role.EMPLOYEE)
                    ? requestRepository.findByTenantIdAndRequesterIdOrderByCreatedAtDesc(p.tenantId(), p.userId())
                    : requestRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId());
            long pending = reqs.stream().filter(r -> r.getStatus() == RequestStatus.PENDING_MANAGER || r.getStatus() == RequestStatus.PENDING_SECURITY).count();
            long highCrit = reqs.stream().filter(r -> r.getRiskBand() == RiskBand.HIGH || r.getRiskBand() == RiskBand.CRITICAL).count();
            String reply = (p.role() == Role.EMPLOYEE)
                    ? String.format("You have %d pending access request(s) out of %d total. Opening My Requests.", pending, reqs.size())
                    : String.format("There are %d pending request(s) in queue, with %d marked HIGH or CRITICAL risk across %d total requests. Opening Access Requests.", pending, highCrit, reqs.size());
            return new AssistantResponse(reply, "REQUESTS_SUMMARY", "requests", null, List.of(), false, guard.piiRedacted());
        }

        // Direct navigation (RBAC-aware)
        if (containsAny(lower, "dashboard", "home", "overview")) {
            return new AssistantResponse("Navigating to Dashboard.", "NAVIGATE", "overview", null, List.of(), false, guard.piiRedacted());
        }
        if (containsAny(lower, "catalog", "application", "sod rule", "roles")) {
            if (p.role() == Role.POLICY_ADMIN || p.role() == Role.SECURITY_REVIEWER) {
                return new AssistantResponse("Opening Applications & SoD Rules.", "NAVIGATE", "catalog", null, List.of(), false, guard.piiRedacted());
            }
            return new AssistantResponse("Applications & Rules administration requires Policy Admin or Security Reviewer role.", "RBAC_DENIED", null, null, List.of(), false, guard.piiRedacted());
        }
        if (containsAny(lower, "audit", "log", "compliance")) {
            if (p.role() == Role.AUDITOR || p.role() == Role.POLICY_ADMIN || p.role() == Role.SECURITY_REVIEWER) {
                return new AssistantResponse("Opening the Immutable Audit Log.", "NAVIGATE", "audit", null, List.of(), false, guard.piiRedacted());
            }
            return new AssistantResponse("Audit Log access requires Auditor, Policy Admin, or Security Reviewer role.", "RBAC_DENIED", null, null, List.of(), false, guard.piiRedacted());
        }
        if (containsAny(lower, "governance", "eval", "evaluation", "controls")) {
            if (p.role() == Role.AUDITOR || p.role() == Role.POLICY_ADMIN || p.role() == Role.SECURITY_REVIEWER) {
                return new AssistantResponse("Opening Controls & AI Evaluation.", "NAVIGATE", "governance", null, List.of(), false, guard.piiRedacted());
            }
            return new AssistantResponse("Controls & Evaluation requires Auditor, Policy Admin, or Security Reviewer role.", "RBAC_DENIED", null, null, List.of(), false, guard.piiRedacted());
        }
        if (containsAny(lower, "open policies", "show policies", "go to policies")) {
            return new AssistantResponse("Opening Policies knowledge base.", "NAVIGATE", "policies", null, List.of(), false, guard.piiRedacted());
        }

        // Default: Policy KB search (read-only grounded RAG)
        var kb = knowledgeBaseAgent.retrieveAndVerify(p.tenantId(), guard.sanitizedText(), null, "", "");
        if (!kb.verifiedCitations().isEmpty()) {
            var top = kb.verifiedCitations().get(0);
            String reply = String.format("From %s (%s): %s", top.policyTitle(), top.policyVersion(), top.supportingQuote());
            return new AssistantResponse(reply, "POLICY_SEARCH", "policies", null, kb.verifiedCitations(), kb.chunkInjectionSeen(), guard.piiRedacted());
        }

        return new AssistantResponse(
                "I couldn't find a matching policy clause. Try asking: 'show my priorities', 'summarize pending requests', 'show open incidents', 'raise incident', or 'new request'.",
                "HELP", null, null, List.of(), false, guard.piiRedacted()
        );
    }

    private boolean containsAny(String haystack, String... needles) {
        for (String n : needles) {
            if (haystack.contains(n)) return true;
        }
        return false;
    }
}
