package com.accesspilot.request;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccessRequestRepository extends JpaRepository<AccessRequest, UUID> {
    List<AccessRequest> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Page<AccessRequest> findByTenantIdOrderByCreatedAtDesc(UUID tenantId, Pageable pageable);
    List<AccessRequest> findByTenantIdAndRequesterIdOrderByCreatedAtDesc(UUID tenantId, UUID requesterId);
    Page<AccessRequest> findByTenantIdAndRequesterIdOrderByCreatedAtDesc(UUID tenantId, UUID requesterId, Pageable pageable);
    Optional<AccessRequest> findByIdAndTenantId(UUID id, UUID tenantId);
    boolean existsByTenantIdAndTargetUserIdAndAccessRoleIdAndStatusIn(
            UUID tenantId, UUID targetUserId, UUID accessRoleId, List<RequestStatus> statuses);
}
