package com.accesspilot.notification;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notification_outbox", uniqueConstraints = {
        @UniqueConstraint(name = "uk_outbox_idempotency", columnNames = {"idempotency_key"})
}, indexes = {
        @Index(name = "idx_outbox_status", columnList = "status, nextAttemptAt")
})
public class NotificationOutbox {

    public enum DeliveryStatus {
        PENDING,
        SENT,
        FAILED
    }

    @Id
    private UUID id;

    @Column(name = "tenant_id")
    private UUID tenantId;

    @Column(name = "idempotency_key", nullable = false, length = 180)
    private String idempotencyKey;

    @Column(nullable = false, length = 60)
    private String templateCode;

    @Column(nullable = false, length = 180)
    private String recipientEmail;

    @Column(nullable = false, length = 220)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String htmlBody;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String textBody;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeliveryStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(length = 500)
    private String lastError;

    @Column(length = 120)
    private String providerMessageId;

    @Column(nullable = false)
    private Instant nextAttemptAt;

    private Instant sentAt;

    @Column(nullable = false)
    private Instant createdAt;

    public NotificationOutbox() {}

    public NotificationOutbox(UUID id, UUID tenantId, String idempotencyKey, String templateCode,
                              String recipientEmail, String subject, String htmlBody, String textBody) {
        this.id = id;
        this.tenantId = tenantId;
        this.idempotencyKey = idempotencyKey;
        this.templateCode = templateCode;
        this.recipientEmail = recipientEmail.toLowerCase();
        this.subject = subject;
        this.htmlBody = htmlBody;
        this.textBody = textBody;
        this.status = DeliveryStatus.PENDING;
        this.attempts = 0;
        this.nextAttemptAt = Instant.now();
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getTemplateCode() { return templateCode; }
    public String getRecipientEmail() { return recipientEmail; }
    public String getSubject() { return subject; }
    public String getHtmlBody() { return htmlBody; }
    public String getTextBody() { return textBody; }
    public DeliveryStatus getStatus() { return status; }
    public void setStatus(DeliveryStatus status) { this.status = status; }
    public int getAttempts() { return attempts; }
    public void setAttempts(int attempts) { this.attempts = attempts; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public String getProviderMessageId() { return providerMessageId; }
    public void setProviderMessageId(String providerMessageId) { this.providerMessageId = providerMessageId; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public void setNextAttemptAt(Instant nextAttemptAt) { this.nextAttemptAt = nextAttemptAt; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
    public Instant getCreatedAt() { return createdAt; }
}
