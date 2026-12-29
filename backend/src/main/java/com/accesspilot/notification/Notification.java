package com.accesspilot.notification;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notif_tenant_user", columnList = "tenant_id, user_id, createdAt"),
        @Index(name = "idx_notif_unread", columnList = "tenant_id, user_id, readAt")
})
public class Notification {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 60)
    private String type;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 600)
    private String message;

    @Column(length = 120)
    private String targetTab;

    @Column(length = 100)
    private String targetEntityId;

    private Instant readAt;

    @Column(nullable = false)
    private Instant createdAt;

    public Notification() {}

    public Notification(UUID id, UUID tenantId, UUID userId, String type, String title,
                        String message, String targetTab, String targetEntityId) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.message = message;
        this.targetTab = targetTab;
        this.targetEntityId = targetEntityId;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public String getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getTargetTab() { return targetTab; }
    public String getTargetEntityId() { return targetEntityId; }
    public Instant getReadAt() { return readAt; }
    public void setReadAt(Instant readAt) { this.readAt = readAt; }
    public Instant getCreatedAt() { return createdAt; }
}
