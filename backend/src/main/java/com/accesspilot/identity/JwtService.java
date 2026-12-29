package com.accesspilot.identity;

import com.accesspilot.common.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    public static final String ISSUER = "accessloom";
    public static final String AUDIENCE = "accessloom-api";
    private static final String DEFAULT_DEV_SECRET = "accesspilot-local-dev-secret-key-must-be-at-least-32-bytes-long-2026";

    private final SecretKey key;
    private final long expirationMinutes;

    public JwtService(AppProperties properties, Environment env) {
        String secret = properties.getSecurity().getJwtSecret();
        boolean isProd = Arrays.stream(env.getActiveProfiles())
                .anyMatch(p -> p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("postgres"));
        if (isProd && (secret == null || secret.length() < 32 || DEFAULT_DEV_SECRET.equals(secret))) {
            throw new IllegalStateException("Production profile requires a strong custom ACCESSPILOT_JWT_SECRET (>= 32 chars).");
        }
        if (secret == null || secret.length() < 32) {
            secret = DEFAULT_DEV_SECRET;
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMinutes = properties.getSecurity().getJwtExpirationMinutes();
    }

    public String generateToken(UserPrincipal principal) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(ISSUER)
                .audience().add(AUDIENCE).and()
                .subject(principal.userId().toString())
                .id(UUID.randomUUID().toString())
                .claim("tenantId", principal.tenantId().toString())
                .claim("tenantSlug", principal.tenantSlug())
                .claim("email", principal.email())
                .claim("displayName", principal.displayName())
                .claim("department", principal.department() != null ? principal.department() : "")
                .claim("role", principal.role().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expirationMinutes, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
    }

    public UserPrincipal parseToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(ISSUER)
                .requireAudience(AUDIENCE)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return new UserPrincipal(
                UUID.fromString(claims.getSubject()),
                UUID.fromString(claims.get("tenantId", String.class)),
                claims.get("tenantSlug", String.class),
                claims.get("email", String.class),
                claims.get("displayName", String.class),
                claims.get("department", String.class),
                Role.valueOf(claims.get("role", String.class))
        );
    }
}
