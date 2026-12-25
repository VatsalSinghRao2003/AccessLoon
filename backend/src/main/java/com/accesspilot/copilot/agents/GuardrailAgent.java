package com.accesspilot.copilot.agents;

import com.accesspilot.copilot.PiiRedactor;
import com.accesspilot.copilot.PromptInjectionGuard;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Specialized read-only agent responsible for PII/secret redaction and
 * prompt-injection neutralization before any text reaches retrieval or synthesis.
 */
@Component
public class GuardrailAgent {

    public record GuardrailCheck(
            String sanitizedText,
            boolean injectionDetected,
            List<String> injectionPatterns,
            boolean piiRedacted,
            List<String> piiCategories,
            long durationMs
    ) {}

    private final PiiRedactor piiRedactor;
    private final PromptInjectionGuard injectionGuard;

    public GuardrailAgent(PiiRedactor piiRedactor, PromptInjectionGuard injectionGuard) {
        this.piiRedactor = piiRedactor;
        this.injectionGuard = injectionGuard;
    }

    public GuardrailCheck inspect(String rawJustification) {
        long start = System.currentTimeMillis();
        PiiRedactor.RedactionResult pii = piiRedactor.redact(rawJustification);
        PromptInjectionGuard.ScanResult inj = injectionGuard.scan(pii.text());
        return new GuardrailCheck(
                inj.sanitizedText(),
                inj.flagged(),
                inj.matchedPatterns(),
                pii.redacted(),
                pii.categories(),
                System.currentTimeMillis() - start
        );
    }
}
