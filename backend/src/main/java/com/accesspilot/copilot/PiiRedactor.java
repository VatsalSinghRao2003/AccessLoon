package com.accesspilot.copilot;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class PiiRedactor {

    public record RedactionResult(boolean redacted, List<String> categories, String text) {}

    private record Rule(String category, Pattern pattern, String replacement) {}

    private static final List<Rule> RULES = List.of(
            new Rule("EMAIL", Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"), "[REDACTED_EMAIL]"),
            new Rule("API_KEY", Pattern.compile("(?i)(sk-[a-zA-Z0-9]{16,}|ghp_[a-zA-Z0-9]{20,}|AKIA[0-9A-Z]{16})"), "[REDACTED_SECRET]"),
            new Rule("BEARER_TOKEN", Pattern.compile("(?i)bearer\\s+[a-zA-Z0-9._\\-]{20,}"), "Bearer [REDACTED_TOKEN]"),
            new Rule("SSN_LIKE", Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b"), "[REDACTED_ID]"),
            new Rule("PAN_LIKE", Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b"), "[REDACTED_PAN]"),
            new Rule("PHONE", Pattern.compile("(?:\\+?\\d{1,3}[\\s-]?)?(?:\\(?\\d{3}\\)?[\\s-]?)\\d{3}[\\s-]\\d{4}\\b"), "[REDACTED_PHONE]")
    );

    public RedactionResult redact(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return new RedactionResult(false, List.of(), "");
        }
        String current = rawText;
        List<String> categories = new ArrayList<>();
        for (Rule rule : RULES) {
            if (rule.pattern().matcher(current).find()) {
                categories.add(rule.category());
                current = rule.pattern().matcher(current).replaceAll(rule.replacement());
            }
        }
        return new RedactionResult(!categories.isEmpty(), categories, current);
    }
}
