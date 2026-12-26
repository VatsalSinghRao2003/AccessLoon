package com.accesspilot.request;

import com.accesspilot.risk.RiskBand;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "access_requests", indexes = {
        @Index(name = "idx_req_tenant_created", columnList = "tenant_id, createdAt"),
        @Index(name = "idx_req_tenant_requester", columnList = "tenant_id, requester_id"),
        @Index(name = "idx_req_tenant_status", columnList = "tenant_id, status"),
        @Index(name = "idx_req_dup_check", columnList = "tenant_id, target_user_id, access_role_id, status")
})
public class AccessRequest {
    @Id
    private UUID id;

    @Version
    private Long version;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "requester_id", nullable = false)
    private UUID requesterId;

    @Column(name = "target_user_id", nullable = false)
    private UUID targetUserId;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "access_role_id", nullable = false)
    private UUID accessRoleId;

    @Column(nullable = false, length = 1000)
    private String justification;

    @Column(nullable = false)
    private int durationDays;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RequestStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RiskBand riskBand;

    @Column(nullable = false)
    private int riskScore;

    @Column(nullable = false)
    private boolean managerApprovalRequired = true;

    @Column(nullable = false)
    private boolean securityApprovalRequired = false;

    @Column(nullable = false)
    private boolean injectionDetected = false;

    @Column(nullable = false)
    private boolean piiRedacted = false;

    @Column(length = 40)
    private String suggestedOutcome;

    @Column(columnDefinition = "TEXT")
    private String evaluationJson; // deterministic rules + blast radius + agent trace + citations

    @Column(length = 60)
    private String ticketReference;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public AccessRequest() {}

    public AccessRequest(UUID id, UUID tenantId, UUID requesterId, UUID targetUserId,
                         UUID applicationId, UUID accessRoleId, String justification,
                         int durationDays, String ticketReference) {
        this.id = id;
        this.tenantId = tenantId;
        this.requesterId = requesterId;
        this.targetUserId = targetUserId;
        this.applicationId = applicationId;
        this.accessRoleId = accessRoleId;
        this.justification = justification;
        this.durationDays = durationDays;
        this.ticketReference = ticketReference;
        this.status = RequestStatus.SUBMITTED;
        this.riskBand = RiskBand.LOW;
        this.riskScore = 0;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Long getVersion() { return version; }
    public UUID getTenantId() { return tenantId; }
    public UUID getRequesterId() { return requesterId; }
    public UUID getTargetUserId() { return targetUserId; }
    public UUID getApplicationId() { return applicationId; }
    public UUID getAccessRoleId() { return accessRoleId; }
    public String getJustification() { return justification; }
    public int getDurationDays() { return durationDays; }
    public RequestStatus getStatus() { return status; }
    public void setStatus(RequestStatus status) { this.status = status; this.updatedAt = Instant.now(); }
    public RiskBand getRiskBand() { return riskBand; }
    public void setRiskBand(RiskBand riskBand) { this.riskBand = riskBand; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int riskScore) { this.riskScore = riskScore; }
    public boolean isManagerApprovalRequired() { return managerApprovalRequired; }
    public void setManagerApprovalRequired(boolean managerApprovalRequired) { this.managerApprovalRequired = managerApprovalRequired; }
    public boolean isSecurityApprovalRequired() { return securityApprovalRequired; }
    public void setSecurityApprovalRequired(boolean securityApprovalRequired) { this.securityApprovalRequired = securityApprovalRequired; }
    public boolean isInjectionDetected() { return injectionDetected; }
    public void setInjectionDetected(boolean injectionDetected) { this.injectionDetected = injectionDetected; }
    public boolean isPiiRedacted() { return piiRedacted; }
    public void setPiiRedacted(boolean piiRedacted) { this.piiRedacted = piiRedacted; }
    public String getSuggestedOutcome() { return suggestedOutcome; }
    public void setSuggestedOutcome(String suggestedOutcome) { this.suggestedOutcome = suggestedOutcome; }
    public String getEvaluationJson() { return evaluationJson; }
    public void setEvaluationJson(String evaluationJson) { this.evaluationJson = evaluationJson; }
    public String getTicketReference() { return ticketReference; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
