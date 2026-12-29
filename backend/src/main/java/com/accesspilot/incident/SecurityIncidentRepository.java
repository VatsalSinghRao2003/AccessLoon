package com.accesspilot.incident;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SecurityIncidentRepository extends JpaRepository<SecurityIncident, UUID> {
    List<SecurityIncident> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    List<SecurityIncident> findByTenantIdAndReporterIdOrderByCreatedAtDesc(UUID tenantId, UUID reporterId);
    Optional<SecurityIncident> findByIdAndTenantId(UUID id, UUID tenantId);
}
