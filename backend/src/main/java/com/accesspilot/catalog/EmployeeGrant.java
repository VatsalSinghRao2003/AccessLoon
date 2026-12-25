package com.accesspilot.catalog;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "employee_grants", indexes = {
        @Index(name = "idx_grant_tenant_user", columnList = "tenant_id, user_id, active")
})
public class EmployeeGrant {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "access_role_id", nullable = false)
    private UUID accessRoleId;

    @Column(nullable = false, length = 80)
    private String roleCode;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private boolean simulated = true;

    @Column(nullable = false)
    private Instant grantedAt;

    public EmployeeGrant() {}

    public EmployeeGrant(UUID id, UUID tenantId, UUID userId, UUID accessRoleId, String roleCode, boolean simulated) {
        this.id = id;
        this.tenantId = tenantId;
        this.userId = userId;
        this.accessRoleId = accessRoleId;
        this.roleCode = roleCode.toUpperCase();
        this.active = true;
        this.simulated = simulated;
        this.grantedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getUserId() { return userId; }
    public UUID getAccessRoleId() { return accessRoleId; }
    public String getRoleCode() { return roleCode; }
    public boolean isActive() { return active; }
    public boolean isSimulated() { return simulated; }
    public Instant getGrantedAt() { return grantedAt; }
}
