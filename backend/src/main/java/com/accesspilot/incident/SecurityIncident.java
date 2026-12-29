package com.accesspilot.incident;

import com.accesspilot.risk.RiskBand;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "security_incidents", indexes = {
        @Index(name = "idx_inc_tenant_created", columnList = "tenant_id, createdAt"),
        @Index(name = "idx_inc_tenant_status", columnList = "tenant_id, status"),
        @Index(name = "idx_inc_tenant_reporter", columnList = "tenant_id, reporter_id")
})
public class SecurityIncident {

    public enum IncidentCategory {
        UNAUTHORIZED_ACCESS,
        SOD_VIOLATION,
        PROMPT_INJECTION,
        EXCESSIVE_PRIVILEGE,
        SUSPICIOUS_ACTIVITY,
        POLICY_BREACH
    }

    public enum IncidentStatus {
        OPEN,
        INVESTIGATING,
        MITIGATED,
        RESOLVED,
        DISMISSED
    }

    @Id
    private UUID id;

    @Version
    private Long version;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "reporter_id", nullable = false)
    private UUID reporterId;

    @Column(nullable = false, length = 180)
    private String reporterEmail;

    @Column(nullable = false, length = 180)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private IncidentCategory category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RiskBand severity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private IncidentStatus status;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "related_request_id")
    private UUID relatedRequestId;

    @Column(nullable = false)
    private int aiRiskScore;

    @Column(nullable = false)
    private boolean injectionDetected;

    @Column(nullable = false)
    private boolean piiRedacted;

    @Column(columnDefinition = "TEXT")
    private String aiAnalysisJson;

    @Column(length = 1000)
    private String resolutionNote;

    @Column(length = 180)
    private String resolvedByEmail;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public SecurityIncident() {}

    public SecurityIncident(UUID id, UUID tenantId, UUID reporterId, String reporterEmail,
                            String title, IncidentCategory category, RiskBand severity,
                            String description, UUID relatedRequestId) {
        this.id = id;
        this.tenantId = tenantId;
        this.reporterId = reporterId;
        this.reporterEmail = reporterEmail;
        this.title = title;
        this.category = category;
        this.severity = severity;
        this.status = IncidentStatus.OPEN;
        this.description = description;
        this.relatedRequestId = relatedRequestId;
        this.aiRiskScore = 0;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Long getVersion() { return version; }
    public UUID getTenantId() { return tenantId; }
    public UUID getReporterId() { return reporterId; }
    public String getReporterEmail() { return reporterEmail; }
    public String getTitle() { return title; }
    public IncidentCategory getCategory() { return category; }
    public RiskBand getSeverity() { return severity; }
    public void setSeverity(RiskBand severity) { this.severity = severity; this.updatedAt = Instant.now(); }
    public IncidentStatus getStatus() { return status; }
    public void setStatus(IncidentStatus status) { this.status = status; this.updatedAt = Instant.now(); }
    public String getDescription() { return description; }
    public UUID getRelatedRequestId() { return relatedRequestId; }
    public int getAiRiskScore() { return aiRiskScore; }
    public void setAiRiskScore(int aiRiskScore) { this.aiRiskScore = aiRiskScore; }
    public boolean isInjectionDetected() { return injectionDetected; }
    public void setInjectionDetected(boolean injectionDetected) { this.injectionDetected = injectionDetected; }
    public boolean isPiiRedacted() { return piiRedacted; }
    public void setPiiRedacted(boolean piiRedacted) { this.piiRedacted = piiRedacted; }
    public String getAiAnalysisJson() { return aiAnalysisJson; }
    public void setAiAnalysisJson(String aiAnalysisJson) { this.aiAnalysisJson = aiAnalysisJson; }
    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }
    public String getResolvedByEmail() { return resolvedByEmail; }
    public void setResolvedByEmail(String resolvedByEmail) { this.resolvedByEmail = resolvedByEmail; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
