package com.accesspilot.notification;

import com.accesspilot.notification.NotificationOutbox.DeliveryStatus;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Reliable notification & email outbox service with idempotency.
 * Email delivery failures NEVER roll back the caller's business transaction.
 */
@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final NotificationOutboxRepository outboxRepository;
    private final EmailProvider emailProvider;
    private final Environment env;

    public NotificationService(NotificationRepository notificationRepository,
                               NotificationOutboxRepository outboxRepository,
                               EmailProvider emailProvider,
                               Environment env) {
        this.notificationRepository = notificationRepository;
        this.outboxRepository = outboxRepository;
        this.emailProvider = emailProvider;
        this.env = env;
    }

    public String getPublicUrl() {
        return env.getProperty("APP_PUBLIC_URL", "https://accessloom.vercel.app").replaceAll("/$", "");
    }

    public void createInApp(UUID tenantId, UUID userId, String type, String title,
                            String message, String targetTab, String targetEntityId) {
        if (tenantId == null || userId == null) return;
        notificationRepository.save(new Notification(
                UUID.randomUUID(), tenantId, userId, type, title, message, targetTab, targetEntityId));
    }

    /**
     * Enqueues a templated email with idempotency key and performs a best-effort send.
     * Uses REQUIRES_NEW so an email error never taints or rolls back the calling transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public NotificationOutbox sendTemplatedEmail(UUID tenantId, String idempotencyKey,
                                                 String templateCode, String recipientEmail,
                                                 Map<String, String> vars) {
        if (outboxRepository.existsByIdempotencyKey(idempotencyKey)) {
            return outboxRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        }
        EmailTemplates.RenderedEmail rendered = EmailTemplates.render(templateCode, vars, getPublicUrl());
        NotificationOutbox outbox = outboxRepository.save(new NotificationOutbox(
                UUID.randomUUID(), tenantId, idempotencyKey, templateCode,
                recipientEmail, rendered.subject(), rendered.html(), rendered.text()));

        try {
            EmailProvider.SendResult result = emailProvider.send(new EmailProvider.EmailMessage(
                    recipientEmail, rendered.subject(), rendered.html(), rendered.text(), idempotencyKey));
            outbox.setAttempts(outbox.getAttempts() + 1);
            if (result.sent()) {
                outbox.setStatus(DeliveryStatus.SENT);
                outbox.setSentAt(Instant.now());
                outbox.setProviderMessageId(result.providerMessageId());
            } else {
                outbox.setStatus(DeliveryStatus.FAILED);
                outbox.setLastError(truncate(result.error(), 450));
                outbox.setNextAttemptAt(Instant.now().plusSeconds(300));
            }
        } catch (Exception e) {
            outbox.setAttempts(outbox.getAttempts() + 1);
            outbox.setStatus(DeliveryStatus.FAILED);
            outbox.setLastError(truncate(e.getMessage(), 450));
            outbox.setNextAttemptAt(Instant.now().plusSeconds(300));
        }
        return outboxRepository.save(outbox);
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
