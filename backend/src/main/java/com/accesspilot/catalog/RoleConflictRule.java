package com.accesspilot.catalog;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "role_conflict_rules")
public class RoleConflictRule {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 80)
    private String ruleCode;

    @Column(nullable = false, length = 80)
    private String roleCodeA;

    @Column(nullable = false, length = 80)
    private String roleCodeB;

    @Column(nullable = false, length = 20)
    private String severity; // HIGH | CRITICAL

    @Column(nullable = false, length = 400)
    private String description;

    @Column(length = 400)
    private String controlGuidance;

    @Column(nullable = false)
    private boolean enabled = true;

    public RoleConflictRule() {}

    public RoleConflictRule(UUID id, UUID tenantId, String ruleCode, String roleCodeA, String roleCodeB,
                            String severity, String description, String controlGuidance) {
        this.id = id;
        this.tenantId = tenantId;
        this.ruleCode = ruleCode.toUpperCase();
        this.roleCodeA = roleCodeA.toUpperCase();
        this.roleCodeB = roleCodeB.toUpperCase();
        this.severity = severity.toUpperCase();
        this.description = description;
        this.controlGuidance = controlGuidance;
        this.enabled = true;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getRuleCode() { return ruleCode; }
    public String getRoleCodeA() { return roleCodeA; }
    public String getRoleCodeB() { return roleCodeB; }
    public String getSeverity() { return severity; }
    public String getDescription() { return description; }
    public String getControlGuidance() { return controlGuidance; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
