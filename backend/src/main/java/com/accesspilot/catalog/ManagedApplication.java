package com.accesspilot.catalog;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "managed_applications", uniqueConstraints = {
        @UniqueConstraint(name = "uk_app_tenant_code", columnNames = {"tenant_id", "code"})
})
public class ManagedApplication {
    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 60)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 120)
    private String category;

    @Column(length = 400)
    private String description;

    @Column(nullable = false)
    private boolean active = true;

    public ManagedApplication() {}

    public ManagedApplication(UUID id, UUID tenantId, String code, String name, String category, String description) {
        this.id = id;
        this.tenantId = tenantId;
        this.code = code.toUpperCase();
        this.name = name;
        this.category = category;
        this.description = description;
        this.active = true;
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public boolean isActive() { return active; }
}
