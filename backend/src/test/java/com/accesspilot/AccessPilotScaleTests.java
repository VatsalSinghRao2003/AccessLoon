package com.accesspilot;

import com.accesspilot.copilot.EmbeddingUtils;
import com.accesspilot.policy.PolicyChunk;
import com.accesspilot.policy.PolicyChunkRepository;
import com.accesspilot.policy.PolicyDocument;
import com.accesspilot.policy.PolicyDocumentRepository;
import com.accesspilot.policy.PolicyStatus;
import com.accesspilot.retrieval.HybridRetrievalService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccessPilotScaleTests {

    @Test
    void hybridRetrievalCachesPerTenantAndEvictsCleanly() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID docId = UUID.randomUUID();

        PolicyDocumentRepository docRepo = Mockito.mock(PolicyDocumentRepository.class);
        PolicyChunkRepository chunkRepo = Mockito.mock(PolicyChunkRepository.class);

        PolicyDocument doc = new PolicyDocument(docId, tenantA, "IAM Policy", "IAM", "v1",
                "ERP_FIN", "iam.md", "abc", UUID.randomUUID());
        doc.setStatus(PolicyStatus.ACTIVE);

        String content = "Vendor creation and payment approval violate segregation of duties.";
        PolicyChunk chunk = new PolicyChunk(UUID.randomUUID(), tenantA, docId, 0, 1,
                "SoD Rules", "ERP_FIN", content, EmbeddingUtils.toJson(EmbeddingUtils.embed(content)), false);

        when(docRepo.findByTenantIdAndStatus(tenantA, PolicyStatus.ACTIVE)).thenReturn(List.of(doc));
        when(chunkRepo.findByTenantIdAndPolicyDocumentIdIn(tenantA, List.of(docId))).thenReturn(List.of(chunk));
        when(docRepo.findByTenantIdAndStatus(tenantB, PolicyStatus.ACTIVE)).thenReturn(List.of());

        HybridRetrievalService svc = new HybridRetrievalService(docRepo, chunkRepo);

        // First search populates cache
        var first = svc.search(tenantA, "segregation of duties payment approval", "ERP_FIN", 5);
        assertEquals(1, first.size());
        // Second search reuses cache (no extra DB hit!)
        var second = svc.search(tenantA, "vendor creation", "ERP_FIN", 5);
        assertEquals(1, second.size());
        verify(docRepo, times(1)).findByTenantIdAndStatus(tenantA, PolicyStatus.ACTIVE);
        verify(chunkRepo, times(1)).findByTenantIdAndPolicyDocumentIdIn(tenantA, List.of(docId));

        // Cross-tenant isolation: Tenant B gets zero results from Tenant A's cache
        var tenantBResults = svc.search(tenantB, "segregation of duties payment approval", "ERP_FIN", 5);
        assertTrue(tenantBResults.isEmpty());

        // Eviction forces reload on next call
        svc.evictTenant(tenantA);
        svc.search(tenantA, "payment approval", "ERP_FIN", 5);
        verify(docRepo, times(2)).findByTenantIdAndStatus(tenantA, PolicyStatus.ACTIVE);
    }
}
