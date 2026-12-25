package com.accesspilot.policy;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PolicyDocumentRepository extends JpaRepository<PolicyDocument, UUID> {
    List<PolicyDocument> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<PolicyDocument> findByTenantIdAndStatus(UUID tenantId, PolicyStatus status);
    Optional<PolicyDocument> findByIdAndTenantId(UUID id, UUID tenantId);
}
