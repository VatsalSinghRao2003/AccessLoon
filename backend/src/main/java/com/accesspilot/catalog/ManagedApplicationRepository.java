package com.accesspilot.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ManagedApplicationRepository extends JpaRepository<ManagedApplication, UUID> {
    List<ManagedApplication> findByTenantIdOrderByNameAsc(UUID tenantId);
    Optional<ManagedApplication> findByTenantIdAndCodeIgnoreCase(UUID tenantId, String code);
}
