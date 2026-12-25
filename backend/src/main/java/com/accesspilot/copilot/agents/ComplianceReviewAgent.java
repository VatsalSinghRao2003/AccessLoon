package com.accesspilot.copilot.agents;

import com.accesspilot.catalog.AccessRole;
import com.accesspilot.catalog.ManagedApplication;
import com.accesspilot.copilot.PolicyAgentService.Citation;
import com.accesspilot.identity.UserAccount;
import com.accesspilot.risk.DeterministicRiskEngine;
import com.accesspilot.risk.RiskBand;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Advisory synthesis agent that merges GuardrailAgent, KnowledgeBaseAgent, and RiskGraphAgent
 * outputs into a human-ready executive brief. Strictly advisory: never grants or revokes access.
 */
@Component
public class ComplianceReviewAgent {

    public record SynthesisResult(
            String suggestedOutcome,
            String summary,
            List<String> riskFlags,
            List<String> missingInformation,
            long durationMs
    ) {}

    public SynthesisResult synthesize(UserAccount target, ManagedApplication app, AccessRole role,
                                      String rawJustification,
                                      GuardrailAgent.GuardrailCheck guardCheck,
                                      KnowledgeBaseAgent.KbResult kbResult,
                                      DeterministicRiskEngine.RiskAssessment risk) {
        long start = System.currentTimeMillis();
        boolean noEvidence = kbResult.retrievedChunks().isEmpty();
        List<Citation> citations = kbResult.verifiedCitations();

        List<String> riskFlags = new ArrayList<>();
        if (guardCheck.injectionDetected()) riskFlags.add("PROMPT_INJECTION_ATTEMPT");
        if (kbResult.chunkInjectionSeen()) riskFlags.add("UNTRUSTED_POLICY_DIRECTIVE");
        if (!risk.blastRadius().conflictingPairs().isEmpty()) riskFlags.add("SOD_CONFLICT");
        if (risk.securityApprovalRequired()) riskFlags.add("SECURITY_REVIEW_REQUIRED");
        if (noEvidence) riskFlags.add("INSUFFICIENT_POLICY_EVIDENCE");

        List<String> missingInfo = new ArrayList<>();
        if (rawJustification == null || rawJustification.trim().length() < 25) {
            missingInfo.add("Business justification is too brief; explain specific task, project, or ticket context.");
        }
        if (noEvidence) {
            missingInfo.add("No matching active policy document covers this role/application in the tenant Knowledge Base.");
        }

        String outcome;
        if (risk.blockedSubmission()) outcome = "REJECT";
        else if (guardCheck.injectionDetected()) outcome = "NEEDS_HUMAN_REVIEW";
        else if (!risk.blastRadius().conflictingPairs().isEmpty() && risk.riskBand() == RiskBand.CRITICAL) outcome = "REJECT";
        else if (!risk.blastRadius().conflictingPairs().isEmpty()) outcome = "NEEDS_HUMAN_REVIEW";
        else if (noEvidence) outcome = "INSUFFICIENT_EVIDENCE";
        else if (risk.securityApprovalRequired() || !missingInfo.isEmpty()) outcome = "NEEDS_HUMAN_REVIEW";
        else outcome = "APPROVE";

        StringBuilder sb = new StringBuilder();
        sb.append("Advisory Brief for ").append(target.getDisplayName())
                .append(" requesting ").append(role.getName()).append(" (").append(role.getCode())
                .append(") on ").append(app.getName()).append(": ");
        if (guardCheck.injectionDetected()) {
            sb.append("GUARDRAIL ALERT — suspicious prompt-override directives were detected and neutralized. ");
            sb.append("Escalated to human review. ");
        }
        if (!risk.blastRadius().conflictingPairs().isEmpty()) {
            sb.append("CRITICAL SoD CONFLICT detected: ")
                    .append(String.join("; ", risk.blastRadius().conflictingPairs())).append(". ");
        } else {
            sb.append("No Segregation-of-Duties conflicts found against ")
                    .append(risk.blastRadius().existingRoles().size()).append(" active grant(s). ");
        }
        sb.append("Deterministic risk band: ").append(risk.riskBand())
                .append(" (score ").append(risk.riskScore()).append("/100). ");
        if (noEvidence) {
            sb.append("No matching active policy clause was found in this organization's Knowledge Base; do not auto-approve.");
        } else {
            sb.append("Grounded in ").append(citations.size()).append(" verified policy citation(s). ");
            sb.append(risk.securityApprovalRequired()
                    ? "Both Manager and Security Reviewer approvals are required."
                    : "Manager approval is required.");
        }

        return new SynthesisResult(outcome, sb.toString(), riskFlags, missingInfo, System.currentTimeMillis() - start);
    }
}
