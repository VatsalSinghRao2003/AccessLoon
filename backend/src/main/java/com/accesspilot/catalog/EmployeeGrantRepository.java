package com.accesspilot.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface EmployeeGrantRepository extends JpaRepository<EmployeeGrant, UUID> {
    List<EmployeeGrant> findByTenantIdAndUserIdAndActiveTrue(UUID tenantId, UUID userId);
    boolean existsByTenantIdAndUserIdAndAccessRoleIdAndActiveTrue(UUID tenantId, UUID userId, UUID accessRoleId);
    List<EmployeeGrant> findByTenantIdAndActiveTrue(UUID tenantId);
}
