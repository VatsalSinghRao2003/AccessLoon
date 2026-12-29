package com.accesspilot.registration;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class TokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final OneTimeTokenRepository tokenRepository;

    public TokenService(OneTimeTokenRepository tokenRepository) {
        this.tokenRepository = tokenRepository;
    }

    public String issueToken(UUID tenantId, UUID targetId, OneTimeToken.TokenType type, Duration ttl) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = sha256(raw);
        tokenRepository.save(new OneTimeToken(
                UUID.randomUUID(), tenantId, targetId, type, hash, Instant.now().plus(ttl)));
        return raw;
    }

    public OneTimeToken consumeToken(String rawToken, OneTimeToken.TokenType expectedType) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException("Invalid or expired token.");
        }
        String hash = sha256(rawToken.trim());
        OneTimeToken token = tokenRepository.findByTokenHashAndTokenType(hash, expectedType)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired token."));
        if (!token.isUsable()) {
            throw new IllegalArgumentException("This token has already been used or has expired.");
        }
        token.setUsedAt(Instant.now());
        return tokenRepository.save(token);
    }

    public static String sha256(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
