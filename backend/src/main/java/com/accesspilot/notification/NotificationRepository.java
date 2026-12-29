package com.accesspilot.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    List<Notification> findTop50ByTenantIdAndUserIdOrderByCreatedAtDesc(UUID tenantId, UUID userId);
    List<Notification> findByTenantIdAndUserIdAndReadAtIsNull(UUID tenantId, UUID userId);
    long countByTenantIdAndUserIdAndReadAtIsNull(UUID tenantId, UUID userId);
    Optional<Notification> findByIdAndTenantIdAndUserId(UUID id, UUID tenantId, UUID userId);
}
