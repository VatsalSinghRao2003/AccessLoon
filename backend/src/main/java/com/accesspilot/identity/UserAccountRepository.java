package com.accesspilot.identity;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    Optional<UserAccount> findByIdAndTenantId(UUID id, UUID tenantId);
    List<UserAccount> findByTenantIdOrderByDisplayNameAsc(UUID tenantId);
    List<UserAccount> findByTenantIdAndRole(UUID tenantId, Role role);
    boolean existsByTenantIdAndEmailIgnoreCase(UUID tenantId, String email);
}
