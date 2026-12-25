package com.accesspilot.copilot;

import com.accesspilot.catalog.AccessRole;
import com.accesspilot.catalog.ManagedApplication;
import com.accesspilot.common.AppProperties;
import com.accesspilot.copilot.agents.ComplianceReviewAgent;
import com.accesspilot.copilot.agents.GuardrailAgent;
import com.accesspilot.copilot.agents.KnowledgeBaseAgent;
import com.accesspilot.copilot.agents.RiskGraphAgent;
import com.accesspilot.identity.UserAccount;
import com.accesspilot.risk.DeterministicRiskEngine;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/**
 * Multi-agent orchestrator coordinating 4 specialized READ-ONLY agents:
 * GuardrailAgent -> KnowledgeBaseAgent -> RiskGraphAgent -> ComplianceReviewAgent.
 * Zero provisioning/grant/revoke tools are exposed to any agent.
 */
@Service
public class PolicyAgentService {

    public record AgentTraceStep(String step, String tool, String summary, long durationMs) {}

    public record Citation(
            UUID sourceChunkId,
            String policyTitle,
            String policyVersion,
            int pageNumber,
            String sectionPath,
            String supportingQuote,
            double relevanceScore,
            boolean verified
    ) {}

    public record GuardrailReport(
            boolean injectionDetected,
            List<String> injectionPatterns,
            boolean piiRedacted,
            List<String> piiCategories,
            int totalCitations,
            int verifiedCitations,
            boolean policyChunkInjectionNeutralized
    ) {}

    public record AgentEvaluationResult(
            String suggestedOutcome,
            String providerMode,
            String summary,
            List<String> riskFlags,
            List<String> missingInformation,
            List<Citation> citations,
            List<AgentTraceStep> trace,
            GuardrailReport guardrails,
            DeterministicRiskEngine.RiskAssessment riskAssessment,
            long totalLatencyMs,
            Instant evaluatedAt
    ) {}

    private final GuardrailAgent guardrailAgent;
    private final KnowledgeBaseAgent knowledgeBaseAgent;
    private final RiskGraphAgent riskGraphAgent;
    private final ComplianceReviewAgent complianceReviewAgent;
    private final AppProperties properties;

    public PolicyAgentService(GuardrailAgent guardrailAgent,
                              KnowledgeBaseAgent knowledgeBaseAgent,
                              RiskGraphAgent riskGraphAgent,
                              ComplianceReviewAgent complianceReviewAgent,
                              AppProperties properties) {
        this.guardrailAgent = guardrailAgent;
        this.knowledgeBaseAgent = knowledgeBaseAgent;
        this.riskGraphAgent = riskGraphAgent;
        this.complianceReviewAgent = complianceReviewAgent;
        this.properties = properties;
    }

    public AgentEvaluationResult evaluateRequest(UUID tenantId, UserAccount target, ManagedApplication app,
                                                 AccessRole role, String rawJustification, int durationDays) {
        long start = System.currentTimeMillis();
        List<AgentTraceStep> trace = new ArrayList<>();

        // 1. GuardrailAgent: PII redaction + prompt-injection scan
        var guard = guardrailAgent.inspect(rawJustification);
        trace.add(new AgentTraceStep("AGENT_GUARDRAIL", "GuardrailAgent",
                "PII redacted=" + guard.piiRedacted() + " " + guard.piiCategories()
                        + " | Injection flagged=" + guard.injectionDetected() + " " + guard.injectionPatterns(),
                guard.durationMs()));

        // 2. KnowledgeBaseAgent: tenant-scoped hybrid search + server-side citation verification
        String query = app.getName() + " " + app.getCode() + " " + role.getName() + " " + role.getCode()
                + " " + role.getSensitivity().name() + " " + target.getDepartment() + " " + guard.sanitizedText()
                + " segregation of duties approval duration";
        var kb = knowledgeBaseAgent.retrieveAndVerify(tenantId, query, app.getCode(), role.getName(), role.getCode());
        trace.add(new AgentTraceStep("AGENT_KNOWLEDGE_BASE", "KnowledgeBaseAgent",
                "Retrieved " + kb.retrievedChunks().size() + " chunk(s); verified "
                        + kb.verifiedCitations().size() + " citation(s)."
                        + (kb.chunkInjectionSeen() ? " Suspicious chunk directive neutralized." : ""),
                kb.durationMs()));

        // 3. RiskGraphAgent: deterministic rules + SoD conflict graph + blast radius
        var riskResult = riskGraphAgent.analyze(tenantId, target, role, durationDays, !kb.retrievedChunks().isEmpty());
        var risk = riskResult.assessment();
        trace.add(new AgentTraceStep("AGENT_RISK_GRAPH", "RiskGraphAgent",
                "RiskBand=" + risk.riskBand() + " (score=" + risk.riskScore() + "), SoD conflicts="
                        + risk.blastRadius().conflictingPairs().size(),
                riskResult.durationMs()));

        // 4. ComplianceReviewAgent: advisory synthesis (deterministic rules always win)
        var synth = complianceReviewAgent.synthesize(target, app, role, rawJustification, guard, kb, risk);
        trace.add(new AgentTraceStep("AGENT_COMPLIANCE_REVIEW",
                "ComplianceReviewAgent(" + properties.getAi().getMode() + ")",
                "Drafted advisory outcome: " + synth.suggestedOutcome() + " (human approval mandatory).",
                synth.durationMs()));

        int verifiedCount = (int) kb.verifiedCitations().stream().filter(Citation::verified).count();
        GuardrailReport guardReport = new GuardrailReport(
                guard.injectionDetected(),
                guard.injectionPatterns(),
                guard.piiRedacted(),
                guard.piiCategories(),
                kb.verifiedCitations().size(),
                verifiedCount,
                kb.chunkInjectionSeen()
        );

        return new AgentEvaluationResult(
                synth.suggestedOutcome(),
                properties.getAi().getMode(),
                synth.summary(),
                synth.riskFlags(),
                synth.missingInformation(),
                kb.verifiedCitations(),
                trace,
                guardReport,
                risk,
                System.currentTimeMillis() - start,
                Instant.now()
        );
    }
}
