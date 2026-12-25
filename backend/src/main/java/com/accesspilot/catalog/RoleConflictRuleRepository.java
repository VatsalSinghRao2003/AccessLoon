package com.accesspilot.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleConflictRuleRepository extends JpaRepository<RoleConflictRule, UUID> {
    List<RoleConflictRule> findByTenantIdAndEnabledTrue(UUID tenantId);
    List<RoleConflictRule> findByTenantIdOrderByRuleCodeAsc(UUID tenantId);
    Optional<RoleConflictRule> findByIdAndTenantId(UUID id, UUID tenantId);
}
