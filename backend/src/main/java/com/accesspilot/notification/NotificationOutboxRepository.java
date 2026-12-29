package com.accesspilot.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, UUID> {
    boolean existsByIdempotencyKey(String idempotencyKey);
    Optional<NotificationOutbox> findByIdempotencyKey(String idempotencyKey);
}
