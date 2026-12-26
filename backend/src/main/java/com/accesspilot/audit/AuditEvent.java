package com.accesspilot.audit;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_events", indexes = {
        @Index(name = "idx_audit_tenant_created", columnList = "tenant_id, createdAt"),
        @Index(name = "idx_audit_tenant_action", columnList = "tenant_id, action")
})
public class AuditEvent {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private UUID actorId;

    @Column(nullable = false, length = 120)
    private String actorEmail;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(nullable = false, length = 60)
    private String entityType;

    @Column(nullable = false, length = 80)
    private String entityId;

    @Column(length = 80)
    private String correlationId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String detailsJson;

    @Column(nullable = false)
    private Instant createdAt;

    public AuditEvent() {}

    public AuditEvent(UUID id, UUID tenantId, UUID actorId, String actorEmail, String action,
                      String entityType, String entityId, String correlationId, String detailsJson) {
        this.id = id;
        this.tenantId = tenantId;
        this.actorId = actorId;
        this.actorEmail = actorEmail;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.correlationId = correlationId;
        this.detailsJson = detailsJson;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getActorId() { return actorId; }
    public String getActorEmail() { return actorEmail; }
    public String getAction() { return action; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public String getCorrelationId() { return correlationId; }
    public String getDetailsJson() { return detailsJson; }
    public Instant getCreatedAt() { return createdAt; }
}
