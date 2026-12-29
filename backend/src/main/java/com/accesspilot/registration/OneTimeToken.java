package com.accesspilot.registration;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * Single-use expiring security token storing ONLY the SHA-256 hash of the token value.
 * Raw token values are NEVER persisted in the database or logged.
 */
@Entity
@Table(name = "one_time_tokens", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ott_hash", columnNames = {"token_hash"})
}, indexes = {
        @Index(name = "idx_ott_target", columnList = "target_id, token_type")
})
public class OneTimeToken {

    public enum TokenType {
        EMAIL_VERIFICATION,
        ACCOUNT_ACTIVATION,
        PASSWORD_RESET
    }

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "token_type", nullable = false, length = 30)
    private TokenType tokenType;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant usedAt;

    @Column(nullable = false)
    private Instant createdAt;

    public OneTimeToken() {}

    public OneTimeToken(UUID id, UUID tenantId, UUID targetId, TokenType tokenType,
                        String tokenHash, Instant expiresAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.targetId = targetId;
        this.tokenType = tokenType;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public UUID getTargetId() { return targetId; }
    public TokenType getTokenType() { return tokenType; }
    public String getTokenHash() { return tokenHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getUsedAt() { return usedAt; }
    public void setUsedAt(Instant usedAt) { this.usedAt = usedAt; }
    public boolean isUsable() { return usedAt == null && Instant.now().isBefore(expiresAt); }
}
