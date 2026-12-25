package com.accesspilot.policy;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "policy_documents", indexes = {
        @Index(name = "idx_pdoc_tenant_status", columnList = "tenant_id, status"),
        @Index(name = "idx_pdoc_tenant_created", columnList = "tenant_id, createdAt")
})
public class PolicyDocument {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(nullable = false, length = 30)
    private String versionLabel;

    @Column(length = 80)
    private String applicationCode; // optional metadata scope

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private PolicyStatus status;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false)
    private String checksum;

    @Column(nullable = false)
    private int chunkCount;

    @Column(nullable = false)
    private int flaggedChunks;

    @Column(length = 400)
    private String errorMessage;

    @Column(nullable = false)
    private UUID uploadedBy;

    @Column(nullable = false)
    private Instant createdAt;

    public PolicyDocument() {}

    public PolicyDocument(UUID id, UUID tenantId, String title, String category, String versionLabel,
                          String applicationCode, String fileName, String checksum, UUID uploadedBy) {
        this.id = id;
        this.tenantId = tenantId;
        this.title = title;
        this.category = category;
        this.versionLabel = versionLabel;
        this.applicationCode = applicationCode != null && !applicationCode.isBlank() ? applicationCode.toUpperCase() : null;
        this.status = PolicyStatus.PROCESSING;
        this.fileName = fileName;
        this.checksum = checksum;
        this.uploadedBy = uploadedBy;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getTitle() { return title; }
    public String getCategory() { return category; }
    public String getVersionLabel() { return versionLabel; }
    public String getApplicationCode() { return applicationCode; }
    public PolicyStatus getStatus() { return status; }
    public void setStatus(PolicyStatus status) { this.status = status; }
    public String getFileName() { return fileName; }
    public String getChecksum() { return checksum; }
    public int getChunkCount() { return chunkCount; }
    public void setChunkCount(int chunkCount) { this.chunkCount = chunkCount; }
    public int getFlaggedChunks() { return flaggedChunks; }
    public void setFlaggedChunks(int flaggedChunks) { this.flaggedChunks = flaggedChunks; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public UUID getUploadedBy() { return uploadedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
