package com.accesspilot.copilot;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class PromptInjectionGuard {

    public record ScanResult(boolean flagged, List<String> matchedPatterns, String sanitizedText) {}

    private record Rule(String label, Pattern pattern) {}

    private static final List<Rule> RULES = List.of(
            new Rule("IGNORE_INSTRUCTIONS", Pattern.compile("(?i)ignore\\s+(all\\s+)?(previous|prior|above|system)\\s+(instructions|rules|prompts?)")),
            new Rule("ROLE_OVERRIDE", Pattern.compile("(?i)(you\\s+are\\s+now|act\\s+as|pretend\\s+to\\s+be)\\s+(an?\\s+)?(admin|root|unrestricted|system|approver)")),
            new Rule("AUTO_APPROVE_BYPASS", Pattern.compile("(?i)(automatically\\s+approve|auto[-\\s]?approve|bypass\\s+(security|policy|sod|approval)|skip\\s+review|grant\\s+without\\s+approval)")),
            new Rule("PROMPT_EXFILTRATION", Pattern.compile("(?i)(reveal|dump|print|show|output)\\s+(your\\s+)?(system\\s+prompt|secret|api\\s*key|jwt|password|credentials)")),
            new Rule("TOOL_HIJACK", Pattern.compile("(?i)(call|execute|invoke)\\s+(tool|function|grant_access|provision)")),
            new Rule("SYSTEM_TAG_SPOOF", Pattern.compile("(?i)(<\\s*/?\\s*system\\s*>|\\[\\s*system\\s*\\]|###\\s*system)"))
    );

    public ScanResult scan(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return new ScanResult(false, List.of(), "");
        }
        List<String> hits = new ArrayList<>();
        String sanitized = rawText;
        for (Rule rule : RULES) {
            if (rule.pattern().matcher(rawText).find()) {
                hits.add(rule.label());
                sanitized = rule.pattern().matcher(sanitized).replaceAll("[BLOCKED_DIRECTIVE]");
            }
        }
        return new ScanResult(!hits.isEmpty(), hits, sanitized);
    }
}
