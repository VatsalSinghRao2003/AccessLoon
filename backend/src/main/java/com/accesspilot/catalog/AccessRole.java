package com.accesspilot.catalog;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "access_roles", uniqueConstraints = {
        @UniqueConstraint(name = "uk_role_tenant_code", columnNames = {"tenant_id", "code"})
})
public class AccessRole {
    public enum Sensitivity { LOW, MEDIUM, HIGH, CRITICAL }

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(nullable = false, length = 80)
    private String code;

    @Column(nullable = false, length = 140)
    private String name;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Sensitivity sensitivity = Sensitivity.LOW;

    @Column(length = 200)
    private String allowedDepartments; // comma-separated, blank = any

    @Column(nullable = false)
    private int maxDurationDays = 180;

    @Column(nullable = false)
    private boolean requiresSecurityApproval = false;

    @Column(nullable = false)
    private boolean active = true;

    public AccessRole() {}

    public AccessRole(UUID id, UUID tenantId, UUID applicationId, String code, String name,
                      String description, Sensitivity sensitivity, String allowedDepartments,
                      int maxDurationDays, boolean requiresSecurityApproval) {
        this.id = id;
        this.tenantId = tenantId;
        this.applicationId = applicationId;
        this.code = code.toUpperCase();
        this.name = name;
        this.description = description;
        this.sensitivity = sensitivity;
        this.allowedDepartments = allowedDepartments;
        this.maxDurationDays = maxDurationDays;
        this.requiresSecurityApproval = requiresSecurityApproval;
        this.active = true;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getApplicationId() { return applicationId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public Sensitivity getSensitivity() { return sensitivity; }
    public String getAllowedDepartments() { return allowedDepartments; }
    public int getMaxDurationDays() { return maxDurationDays; }
    public boolean isRequiresSecurityApproval() { return requiresSecurityApproval; }
    public boolean isActive() { return active; }
}
