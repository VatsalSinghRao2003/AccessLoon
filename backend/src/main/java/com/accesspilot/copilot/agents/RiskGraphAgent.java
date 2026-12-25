package com.accesspilot.copilot.agents;

import com.accesspilot.catalog.AccessRole;
import com.accesspilot.identity.UserAccount;
import com.accesspilot.risk.DeterministicRiskEngine;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Specialized read-only agent wrapping the deterministic SoD conflict graph & blast-radius engine.
 * Always takes precedence over advisory LLM recommendations.
 */
@Component
public class RiskGraphAgent {

    public record RiskAgentResult(DeterministicRiskEngine.RiskAssessment assessment, long durationMs) {}

    private final DeterministicRiskEngine riskEngine;

    public RiskGraphAgent(DeterministicRiskEngine riskEngine) {
        this.riskEngine = riskEngine;
    }

    public RiskAgentResult analyze(UUID tenantId, UserAccount target, AccessRole role,
                                   int durationDays, boolean hasPolicyEvidence) {
        long start = System.currentTimeMillis();
        DeterministicRiskEngine.RiskAssessment assessment = riskEngine.evaluate(
                tenantId, target, role, durationDays, hasPolicyEvidence);
        return new RiskAgentResult(assessment, System.currentTimeMillis() - start);
    }
}
