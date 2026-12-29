package com.accesspilot.registration;

import com.accesspilot.identity.Role;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "registration_requests", indexes = {
        @Index(name = "idx_reg_tenant_status", columnList = "tenant_id, status"),
        @Index(name = "idx_reg_email", columnList = "email")
})
public class RegistrationRequest {

    public enum Status {
        PENDING_EMAIL_VERIFICATION,
        PENDING_APPROVAL,
        APPROVED_PENDING_ACTIVATION,
        ACTIVE,
        REJECTED,
        SUSPENDED
    }

    @Id
    private UUID id;

    @Version
    private Long version;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 80)
    private String tenantSlug;

    @Column(nullable = false, length = 120)
    private String fullName;

    @Column(nullable = false, length = 180)
    private String email;

    @Column(length = 100)
    private String department;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Role requestedRole;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    private Role approvedRole;

    @Column(nullable = false, length = 1000)
    private String justification;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Status status;

    private Instant emailVerifiedAt;
    private UUID reviewedByUserId;
    @Column(length = 180)
    private String reviewedByEmail;
    @Column(length = 600)
    private String rejectionReason;
    private Instant reviewedAt;
    private UUID createdUserId;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public RegistrationRequest() {}

    public RegistrationRequest(UUID id, UUID tenantId, String tenantSlug, String fullName,
                               String email, String department, Role requestedRole, String justification) {
        this.id = id;
        this.tenantId = tenantId;
        this.tenantSlug = tenantSlug;
        this.fullName = fullName;
        this.email = email.toLowerCase();
        this.department = department;
        this.requestedRole = requestedRole;
        this.justification = justification;
        this.status = Status.PENDING_EMAIL_VERIFICATION;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Long getVersion() { return version; }
    public UUID getTenantId() { return tenantId; }
    public String getTenantSlug() { return tenantSlug; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getDepartment() { return department; }
    public Role getRequestedRole() { return requestedRole; }
    public Role getApprovedRole() { return approvedRole; }
    public void setApprovedRole(Role approvedRole) { this.approvedRole = approvedRole; }
    public String getJustification() { return justification; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; this.updatedAt = Instant.now(); }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public void setEmailVerifiedAt(Instant emailVerifiedAt) { this.emailVerifiedAt = emailVerifiedAt; }
    public UUID getReviewedByUserId() { return reviewedByUserId; }
    public void setReviewedByUserId(UUID reviewedByUserId) { this.reviewedByUserId = reviewedByUserId; }
    public String getReviewedByEmail() { return reviewedByEmail; }
    public void setReviewedByEmail(String reviewedByEmail) { this.reviewedByEmail = reviewedByEmail; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public UUID getCreatedUserId() { return createdUserId; }
    public void setCreatedUserId(UUID createdUserId) { this.createdUserId = createdUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
