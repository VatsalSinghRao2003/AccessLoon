package com.accesspilot.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccessRoleRepository extends JpaRepository<AccessRole, UUID> {
    List<AccessRole> findByTenantIdOrderByNameAsc(UUID tenantId);
    Optional<AccessRole> findByIdAndTenantId(UUID id, UUID tenantId);
    Optional<AccessRole> findByTenantIdAndCodeIgnoreCase(UUID tenantId, String code);
}
