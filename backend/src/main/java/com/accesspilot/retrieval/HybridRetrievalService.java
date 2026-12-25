package com.accesspilot.retrieval;

import com.accesspilot.copilot.EmbeddingUtils;
import com.accesspilot.policy.PolicyChunk;
import com.accesspilot.policy.PolicyChunkRepository;
import com.accesspilot.policy.PolicyDocument;
import com.accesspilot.policy.PolicyDocumentRepository;
import com.accesspilot.policy.PolicyStatus;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tenant-scoped hybrid vector + keyword retrieval service.
 * Keeps a lightweight, thread-safe per-tenant cache of pre-parsed vectors and token sets
 * to minimize GC/CPU and DB load on vertical scale. Evicted on policy ingest/archive.
 * In multi-instance horizontal deployments, replace this map with Redis / pgvector HNSW.
 */
@Service
public class HybridRetrievalService {

    public record RetrievedChunk(
            UUID chunkId,
            UUID policyDocumentId,
            String policyTitle,
            String versionLabel,
            String category,
            int pageNumber,
            String sectionPath,
            String content,
            boolean injectionFlagged,
            double vectorScore,
            double keywordScore,
            double finalScore
    ) {}

    private record CachedChunk(
            UUID chunkId,
            UUID policyDocumentId,
            String policyTitle,
            String versionLabel,
            String category,
            int pageNumber,
            String sectionPath,
            String applicationCode,
            String content,
            boolean injectionFlagged,
            double[] vector,
            Set<String> tokens
    ) {}

    private final PolicyDocumentRepository documentRepository;
    private final PolicyChunkRepository chunkRepository;
    private final ConcurrentHashMap<UUID, List<CachedChunk>> tenantCache = new ConcurrentHashMap<>();

    public HybridRetrievalService(PolicyDocumentRepository documentRepository,
                                  PolicyChunkRepository chunkRepository) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
    }

    public void evictTenant(UUID tenantId) {
        if (tenantId != null) {
            tenantCache.remove(tenantId);
        }
    }

    public int cachedTenantCount() {
        return tenantCache.size();
    }

    public List<RetrievedChunk> search(UUID tenantId, String query, String applicationCode, int topK) {
        List<CachedChunk> cached = tenantCache.computeIfAbsent(tenantId, this::loadActiveChunks);
        if (cached.isEmpty()) return List.of();

        double[] queryVec = EmbeddingUtils.embed(query);
        Set<String> queryTokens = new HashSet<>(EmbeddingUtils.tokenize(query));
        String appUpper = applicationCode != null ? applicationCode.toUpperCase(Locale.ROOT) : null;

        List<RetrievedChunk> scored = new ArrayList<>(cached.size());
        for (CachedChunk chunk : cached) {
            double vectorScore = EmbeddingUtils.cosine(queryVec, chunk.vector());
            double keywordScore = computeOverlapScore(queryTokens, chunk.tokens());
            double metadataBoost = (appUpper != null && appUpper.equals(chunk.applicationCode())) ? 0.12 : 0.0;

            double finalScore = Math.min(1.0, (0.58 * vectorScore) + (0.42 * keywordScore) + metadataBoost);
            if (finalScore >= 0.08) {
                scored.add(new RetrievedChunk(
                        chunk.chunkId(),
                        chunk.policyDocumentId(),
                        chunk.policyTitle(),
                        chunk.versionLabel(),
                        chunk.category(),
                        chunk.pageNumber(),
                        chunk.sectionPath(),
                        chunk.content(),
                        chunk.injectionFlagged(),
                        round3(vectorScore),
                        round3(keywordScore),
                        round3(finalScore)
                ));
            }
        }

        scored.sort(Comparator.comparingDouble(RetrievedChunk::finalScore).reversed());
        return scored.stream().limit(Math.max(1, topK)).toList();
    }

    private List<CachedChunk> loadActiveChunks(UUID tenantId) {
        List<PolicyDocument> activeDocs = documentRepository.findByTenantIdAndStatus(tenantId, PolicyStatus.ACTIVE);
        if (activeDocs.isEmpty()) return List.of();

        Map<UUID, PolicyDocument> docMap = new HashMap<>(activeDocs.size());
        List<UUID> activeDocIds = new ArrayList<>(activeDocs.size());
        for (PolicyDocument doc : activeDocs) {
            docMap.put(doc.getId(), doc);
            activeDocIds.add(doc.getId());
        }

        List<PolicyChunk> chunks = chunkRepository.findByTenantIdAndPolicyDocumentIdIn(tenantId, activeDocIds);
        if (chunks.isEmpty()) return List.of();

        List<CachedChunk> list = new ArrayList<>(chunks.size());
        for (PolicyChunk chunk : chunks) {
            PolicyDocument doc = docMap.get(chunk.getPolicyDocumentId());
            if (doc == null) continue;
            Set<String> tokens = new HashSet<>(EmbeddingUtils.tokenize(
                    doc.getTitle() + " " + doc.getCategory() + " " + chunk.getSectionPath() + " " + chunk.getContent()
            ));
            list.add(new CachedChunk(
                    chunk.getId(),
                    doc.getId(),
                    doc.getTitle(),
                    doc.getVersionLabel(),
                    doc.getCategory(),
                    chunk.getPageNumber(),
                    chunk.getSectionPath(),
                    chunk.getApplicationCode(),
                    chunk.getContent(),
                    chunk.isInjectionFlagged(),
                    EmbeddingUtils.fromJson(chunk.getEmbeddingJson()),
                    Collections.unmodifiableSet(tokens)
            ));
        }
        return Collections.unmodifiableList(list);
    }

    private double computeOverlapScore(Set<String> queryTokens, Set<String> chunkTokens) {
        if (queryTokens.isEmpty() || chunkTokens.isEmpty()) return 0.0;
        int matched = 0;
        for (String t : queryTokens) {
            if (chunkTokens.contains(t)) matched++;
        }
        return (double) matched / queryTokens.size();
    }

    private double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
