package com.accesspilot.policy;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface PolicyChunkRepository extends JpaRepository<PolicyChunk, UUID> {
    List<PolicyChunk> findByTenantIdAndPolicyDocumentIdIn(UUID tenantId, List<UUID> policyDocumentIds);
    List<PolicyChunk> findByTenantIdAndPolicyDocumentIdOrderByChunkIndexAsc(UUID tenantId, UUID policyDocumentId);
    void deleteByTenantIdAndPolicyDocumentId(UUID tenantId, UUID policyDocumentId);
}
