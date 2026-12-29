package com.accesspilot.registration;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RegistrationRequestRepository extends JpaRepository<RegistrationRequest, UUID> {
    List<RegistrationRequest> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
    Optional<RegistrationRequest> findByIdAndTenantId(UUID id, UUID tenantId);
    boolean existsByTenantIdAndEmailIgnoreCaseAndStatusIn(UUID tenantId, String email, List<RegistrationRequest.Status> statuses);
}
