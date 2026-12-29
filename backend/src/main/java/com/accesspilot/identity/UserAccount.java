package com.accesspilot.identity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_accounts", uniqueConstraints = {
        @UniqueConstraint(name = "uk_user_tenant_email", columnNames = {"tenant_id", "email"})
})
public class UserAccount {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 160)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 120)
    private String displayName;

    @Column(length = 80)
    private String department;

    @Column(length = 120)
    private String jobTitle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Role role;

    private UUID managerId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private Instant createdAt;

    public UserAccount() {}

    public UserAccount(UUID id, UUID tenantId, String email, String passwordHash, String displayName,
                       String department, String jobTitle, Role role, UUID managerId, boolean active) {
        this.id = id;
        this.tenantId = tenantId;
        this.email = email.toLowerCase();
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.department = department;
        this.jobTitle = jobTitle;
        this.role = role;
        this.managerId = managerId;
        this.active = active;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public String getDepartment() { return department; }
    public String getJobTitle() { return jobTitle; }
    public Role getRole() { return role; }
    public UUID getManagerId() { return managerId; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public void setRole(Role role) { this.role = role; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setDepartment(String department) { this.department = department; }
    public Instant getCreatedAt() { return createdAt; }
}
