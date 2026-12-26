package com.accesspilot.policy;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "policy_chunks", indexes = {
        @Index(name = "idx_pchunk_tenant_doc", columnList = "tenant_id, policy_document_id")
})
public class PolicyChunk {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "policy_document_id", nullable = false)
    private UUID policyDocumentId;

    @Column(nullable = false)
    private int chunkIndex;

    @Column(nullable = false)
    private int pageNumber;

    @Column(length = 255)
    private String sectionPath;

    @Column(length = 80)
    private String applicationCode;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String embeddingJson;

    @Column(nullable = false)
    private boolean injectionFlagged;

    @Column(nullable = false)
    private Instant createdAt;

    public PolicyChunk() {}

    public PolicyChunk(UUID id, UUID tenantId, UUID policyDocumentId, int chunkIndex, int pageNumber,
                       String sectionPath, String applicationCode, String content,
                       String embeddingJson, boolean injectionFlagged) {
        this.id = id;
        this.tenantId = tenantId;
        this.policyDocumentId = policyDocumentId;
        this.chunkIndex = chunkIndex;
        this.pageNumber = pageNumber;
        this.sectionPath = sectionPath;
        this.applicationCode = applicationCode;
        this.content = content;
        this.embeddingJson = embeddingJson;
        this.injectionFlagged = injectionFlagged;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getPolicyDocumentId() { return policyDocumentId; }
    public int getChunkIndex() { return chunkIndex; }
    public int getPageNumber() { return pageNumber; }
    public String getSectionPath() { return sectionPath; }
    public String getApplicationCode() { return applicationCode; }
    public String getContent() { return content; }
    public String getEmbeddingJson() { return embeddingJson; }
    public boolean isInjectionFlagged() { return injectionFlagged; }
    public Instant getCreatedAt() { return createdAt; }
}
