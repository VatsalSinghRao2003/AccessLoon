package com.accesspilot.tenant;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tenants")
public class Tenant {
    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 80)
    private String slug;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 80)
    private String industry;

    @Column(length = 60)
    private String templateCode;

    @Column(nullable = false)
    private boolean onboardingComplete;

    @Column(nullable = false)
    private Instant createdAt;

    public Tenant() {}

    public Tenant(UUID id, String slug, String name, String industry, String templateCode, boolean onboardingComplete) {
        this.id = id;
        this.slug = slug;
        this.name = name;
        this.industry = industry;
        this.templateCode = templateCode;
        this.onboardingComplete = onboardingComplete;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getTemplateCode() { return templateCode; }
    public void setTemplateCode(String templateCode) { this.templateCode = templateCode; }
    public boolean isOnboardingComplete() { return onboardingComplete; }
    public void setOnboardingComplete(boolean onboardingComplete) { this.onboardingComplete = onboardingComplete; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
