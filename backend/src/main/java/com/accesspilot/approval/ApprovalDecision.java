package com.accesspilot.approval;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "approval_decisions")
public class ApprovalDecision {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    @Column(nullable = false)
    private UUID actorId;

    @Column(nullable = false, length = 120)
    private String actorEmail;

    @Column(nullable = false, length = 40)
    private String actorRole;

    @Column(nullable = false, length = 30)
    private String decision; // APPROVE | REJECT | NEEDS_INFORMATION

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(length = 40)
    private String aiHelpful; // HELPFUL | NOT_HELPFUL | null

    @Column(nullable = false)
    private Instant createdAt;

    public ApprovalDecision() {}

    public ApprovalDecision(UUID id, UUID tenantId, UUID requestId, UUID actorId, String actorEmail,
                            String actorRole, String decision, String reason, String aiHelpful) {
        this.id = id;
        this.tenantId = tenantId;
        this.requestId = requestId;
        this.actorId = actorId;
        this.actorEmail = actorEmail;
        this.actorRole = actorRole;
        this.decision = decision.toUpperCase();
        this.reason = reason;
        this.aiHelpful = aiHelpful;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getRequestId() { return requestId; }
    public UUID getActorId() { return actorId; }
    public String getActorEmail() { return actorEmail; }
    public String getActorRole() { return actorRole; }
    public String getDecision() { return decision; }
    public String getReason() { return reason; }
    public String getAiHelpful() { return aiHelpful; }
    public Instant getCreatedAt() { return createdAt; }
}
