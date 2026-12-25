package com.accesspilot.risk;

import com.accesspilot.catalog.*;
import com.accesspilot.identity.UserAccount;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class DeterministicRiskEngine {

    public record RuleResult(String ruleCode, String outcome, String severity, String explanation) {}

    public record BlastRadiusNode(String id, String label, String type, String riskLevel) {}
    public record BlastRadiusEdge(String from, String to, String label, String severity) {}
    public record BlastRadius(
            List<String> existingRoles,
            String requestedRole,
            List<String> conflictingPairs,
            List<BlastRadiusNode> nodes,
            List<BlastRadiusEdge> edges
    ) {}

    public record RiskAssessment(
            RiskBand riskBand,
            int riskScore,
            boolean managerApprovalRequired,
            boolean securityApprovalRequired,
            boolean blockedSubmission,
            List<RuleResult> rules,
            BlastRadius blastRadius
    ) {}

    private final EmployeeGrantRepository grantRepository;
    private final RoleConflictRuleRepository conflictRuleRepository;

    public DeterministicRiskEngine(EmployeeGrantRepository grantRepository,
                                   RoleConflictRuleRepository conflictRuleRepository) {
        this.grantRepository = grantRepository;
        this.conflictRuleRepository = conflictRuleRepository;
    }

    public RiskAssessment evaluate(UUID tenantId, UserAccount target, AccessRole requestedRole,
                                   int requestedDurationDays, boolean hasPolicyEvidence) {
        List<RuleResult> results = new ArrayList<>();
        int score = 0;
        boolean securityRequired = requestedRole.isRequiresSecurityApproval();
        boolean blocked = false;

        if (!requestedRole.isActive()) {
            results.add(new RuleResult("ROLE_INACTIVE", "FAIL", "CRITICAL", "Requested role is disabled."));
            blocked = true;
            score += 100;
        } else {
            results.add(new RuleResult("ROLE_ACTIVE", "PASS", "LOW", "Requested role is active in the catalog."));
        }

        if (!target.isActive()) {
            results.add(new RuleResult("TARGET_INACTIVE", "FAIL", "CRITICAL", "Target employee account is inactive."));
            blocked = true;
            score += 100;
        }

        // Sensitivity baseline
        switch (requestedRole.getSensitivity()) {
            case LOW -> {
                score += 10;
                results.add(new RuleResult("PRIVILEGE_SENSITIVITY", "PASS", "LOW", "Standard LOW sensitivity role."));
            }
            case MEDIUM -> {
                score += 25;
                results.add(new RuleResult("PRIVILEGE_SENSITIVITY", "WARN", "MEDIUM", "MEDIUM sensitivity role requires careful justification."));
            }
            case HIGH -> {
                score += 45;
                securityRequired = true;
                results.add(new RuleResult("PRIVILEGE_SENSITIVITY", "WARN", "HIGH", "HIGH sensitivity role triggers mandatory security review."));
            }
            case CRITICAL -> {
                score += 65;
                securityRequired = true;
                results.add(new RuleResult("PRIVILEGED_ROLE", "WARN", "CRITICAL", "CRITICAL privileged role requires manager + security approval."));
            }
        }

        // Duration check
        if (requestedDurationDays > requestedRole.getMaxDurationDays()) {
            score += 20;
            results.add(new RuleResult("EXCESSIVE_DURATION", "WARN", "MEDIUM",
                    "Requested duration (" + requestedDurationDays + "d) exceeds role max (" + requestedRole.getMaxDurationDays() + "d)."));
        } else {
            results.add(new RuleResult("DURATION_POLICY", "PASS", "LOW",
                    "Duration (" + requestedDurationDays + "d) is within max limit (" + requestedRole.getMaxDurationDays() + "d)."));
        }

        // Department eligibility
        String allowedDepts = requestedRole.getAllowedDepartments();
        if (allowedDepts != null && !allowedDepts.isBlank() && target.getDepartment() != null) {
            boolean allowed = Arrays.stream(allowedDepts.split(","))
                    .map(String::trim)
                    .anyMatch(d -> d.equalsIgnoreCase(target.getDepartment()));
            if (!allowed) {
                score += 30;
                securityRequired = true;
                results.add(new RuleResult("DEPARTMENT_ELIGIBILITY", "WARN", "HIGH",
                        "Employee department '" + target.getDepartment() + "' is outside allowed departments [" + allowedDepts + "]."));
            } else {
                results.add(new RuleResult("DEPARTMENT_ELIGIBILITY", "PASS", "LOW",
                        "Department '" + target.getDepartment() + "' is eligible for this role."));
            }
        }

        // Active grants + SoD Conflict Graph
        List<EmployeeGrant> activeGrants = grantRepository.findByTenantIdAndUserIdAndActiveTrue(tenantId, target.getId());
        Set<String> heldCodes = new LinkedHashSet<>();
        for (EmployeeGrant g : activeGrants) {
            heldCodes.add(g.getRoleCode().toUpperCase(Locale.ROOT));
        }
        String reqCode = requestedRole.getCode().toUpperCase(Locale.ROOT);
        if (heldCodes.contains(reqCode)) {
            results.add(new RuleResult("DUPLICATE_ACTIVE_GRANT", "WARN", "MEDIUM",
                    "Employee already holds an active grant for " + reqCode + "."));
            score += 10;
        }

        List<RoleConflictRule> conflictRules = conflictRuleRepository.findByTenantIdAndEnabledTrue(tenantId);
        List<String> conflictingPairs = new ArrayList<>();
        List<BlastRadiusNode> nodes = new ArrayList<>();
        List<BlastRadiusEdge> edges = new ArrayList<>();

        nodes.add(new BlastRadiusNode("USER", target.getDisplayName(), "USER", "LOW"));
        nodes.add(new BlastRadiusNode(reqCode, requestedRole.getName(), "REQUESTED_ROLE", requestedRole.getSensitivity().name()));
        edges.add(new BlastRadiusEdge("USER", reqCode, "requests", requestedRole.getSensitivity().name()));

        for (String existing : heldCodes) {
            nodes.add(new BlastRadiusNode(existing, existing, "EXISTING_ROLE", "MEDIUM"));
            edges.add(new BlastRadiusEdge("USER", existing, "holds", "LOW"));
        }

        for (RoleConflictRule rule : conflictRules) {
            String a = rule.getRoleCodeA().toUpperCase(Locale.ROOT);
            String b = rule.getRoleCodeB().toUpperCase(Locale.ROOT);
            boolean conflict = (reqCode.equals(a) && heldCodes.contains(b)) || (reqCode.equals(b) && heldCodes.contains(a));
            if (conflict) {
                String existingMatch = reqCode.equals(a) ? b : a;
                String pairLabel = existingMatch + " + " + reqCode + " (" + rule.getRuleCode() + ")";
                conflictingPairs.add(pairLabel);
                securityRequired = true;
                int penalty = "CRITICAL".equalsIgnoreCase(rule.getSeverity()) ? 50 : 35;
                score += penalty;
                results.add(new RuleResult("SOD_CONFLICT", "FAIL", rule.getSeverity(),
                        rule.getRuleCode() + ": " + rule.getDescription() + " [Existing: " + existingMatch + "]"));
                edges.add(new BlastRadiusEdge(existingMatch, reqCode, "SoD: " + rule.getRuleCode(), rule.getSeverity()));
            }
        }
        if (conflictingPairs.isEmpty()) {
            results.add(new RuleResult("SOD_CONFLICT", "PASS", "LOW",
                    "No segregation-of-duties conflicts detected against active entitlements."));
        }

        if (!hasPolicyEvidence) {
            score += 20;
            results.add(new RuleResult("NO_POLICY_EVIDENCE", "WARN", "MEDIUM",
                    "No matching active policy clause retrieved from the Knowledge Base. Human review required."));
        } else {
            results.add(new RuleResult("POLICY_EVIDENCE", "PASS", "LOW",
                    "Applicable active policy clauses retrieved and verified."));
        }

        score = Math.min(100, score);
        RiskBand band;
        if (!conflictingPairs.isEmpty() && score >= 80 || score >= 85) {
            band = RiskBand.CRITICAL;
        } else if (!conflictingPairs.isEmpty() || score >= 50) {
            band = RiskBand.HIGH;
        } else if (score >= 25) {
            band = RiskBand.MEDIUM;
        } else {
            band = RiskBand.LOW;
        }

        return new RiskAssessment(
                band,
                score,
                true, // Always require at least manager approval in MVP (never auto-approve)
                securityRequired,
                blocked,
                results,
                new BlastRadius(new ArrayList<>(heldCodes), reqCode, conflictingPairs, nodes, edges)
        );
    }
}
