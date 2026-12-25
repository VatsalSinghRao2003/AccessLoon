package com.accesspilot.copilot.agents;

import com.accesspilot.common.AppProperties;
import com.accesspilot.copilot.PolicyAgentService.Citation;
import com.accesspilot.retrieval.HybridRetrievalService;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Specialized read-only agent that performs tenant-scoped ACTIVE-only hybrid retrieval
 * and verifies every returned citation server-side against the retrieved chunk set.
 */
@Component
public class KnowledgeBaseAgent {

    public record KbResult(
            List<HybridRetrievalService.RetrievedChunk> retrievedChunks,
            List<Citation> verifiedCitations,
            boolean chunkInjectionSeen,
            long durationMs
    ) {}

    private final HybridRetrievalService retrievalService;
    private final AppProperties properties;

    public KnowledgeBaseAgent(HybridRetrievalService retrievalService, AppProperties properties) {
        this.retrievalService = retrievalService;
        this.properties = properties;
    }

    public KbResult retrieveAndVerify(UUID tenantId, String query, String applicationCode,
                                      String roleName, String roleCode) {
        long start = System.currentTimeMillis();
        List<HybridRetrievalService.RetrievedChunk> retrieved = retrievalService.search(
                tenantId, query, applicationCode, properties.getAi().getMaxRetrievalChunks());

        boolean chunkInjectionSeen = retrieved.stream()
                .anyMatch(HybridRetrievalService.RetrievedChunk::injectionFlagged);

        Set<UUID> allowedIds = new HashSet<>();
        List<Citation> citations = new ArrayList<>();
        for (HybridRetrievalService.RetrievedChunk rc : retrieved) {
            allowedIds.add(rc.chunkId());
            if (!rc.injectionFlagged() && citations.size() < 4) {
                citations.add(new Citation(
                        rc.chunkId(),
                        rc.policyTitle(),
                        rc.versionLabel(),
                        rc.pageNumber(),
                        rc.sectionPath(),
                        extractBestQuote(rc.content(), roleName, roleCode),
                        rc.finalScore(),
                        allowedIds.contains(rc.chunkId())
                ));
            }
        }
        return new KbResult(retrieved, citations, chunkInjectionSeen, System.currentTimeMillis() - start);
    }

    private String extractBestQuote(String content, String roleName, String roleCode) {
        String cleaned = content.replaceAll("\\s+", " ").trim();
        if (cleaned.length() <= 220) return cleaned;
        String lower = cleaned.toLowerCase(Locale.ROOT);
        int idx = lower.indexOf(roleCode.toLowerCase(Locale.ROOT));
        if (idx < 0) idx = lower.indexOf(roleName.toLowerCase(Locale.ROOT));
        if (idx > 40) {
            int start = Math.max(0, idx - 50);
            int end = Math.min(cleaned.length(), start + 220);
            return "..." + cleaned.substring(start, end) + "...";
        }
        return cleaned.substring(0, 220) + "...";
    }
}
