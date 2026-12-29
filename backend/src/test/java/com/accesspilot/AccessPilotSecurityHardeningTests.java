package com.accesspilot;

import com.accesspilot.common.AppProperties;
import com.accesspilot.common.HealthPingController;
import com.accesspilot.identity.AuthController;
import com.accesspilot.identity.AuthController.LoginRequest;
import com.accesspilot.identity.JwtService;
import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserPrincipal;
import com.accesspilot.ingestion.PolicyIngestionService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("dev")
class AccessPilotSecurityHardeningTests {

    @Autowired
    private JwtService jwtService;
    @Autowired
    private AppProperties appProperties;
    @Autowired
    private AuthController authController;
    @Autowired
    private PolicyIngestionService ingestionService;
    @Autowired
    private HealthPingController healthPingController;

    @Test
    void jwtEnforcesIssuerAndAudience() {
        UserPrincipal p = new UserPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), "northstar",
                "test@example.test", "Test User", "Security", Role.EMPLOYEE);
        String valid = jwtService.generateToken(p);
        UserPrincipal parsed = jwtService.parseToken(valid);
        assertThat(parsed.email()).isEqualTo(p.email());
        assertThat(parsed.tenantId()).isEqualTo(p.tenantId());

        // Forge a token signed with same secret but wrong issuer
        SecretKey key = Keys.hmacShaKeyFor(appProperties.getSecurity().getJwtSecret().getBytes(StandardCharsets.UTF_8));
        String wrongIssuer = Jwts.builder()
                .issuer("other-app")
                .audience().add(JwtService.AUDIENCE).and()
                .subject(p.userId().toString())
                .claim("tenantId", p.tenantId().toString())
                .claim("tenantSlug", p.tenantSlug())
                .claim("email", p.email())
                .claim("displayName", p.displayName())
                .claim("department", p.department())
                .claim("role", p.role().name())
                .expiration(Date.from(Instant.now().plus(10, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact();
        assertThatThrownBy(() -> jwtService.parseToken(wrongIssuer)).isInstanceOf(Exception.class);
    }

    @Test
    void invalidPasswordThrowsBadCredentials() {
        assertThatThrownBy(() -> authController.login(new LoginRequest("alex.employee@example.test", "wrong-password", "northstar")))
                .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void spoofedPdfWithoutMagicBytesIsRejected() {
        MockMultipartFile spoofed = new MockMultipartFile(
                "file", "../evil/fake.pdf", "application/pdf",
                "NOT A REAL PDF FILE".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> ingestionService.ingestFile(
                UUID.randomUUID(), UUID.randomUUID(), "admin@example.test",
                "Spoofed Policy", "SECURITY", "v1.0", null, spoofed))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("valid PDF");
    }

    @Test
    void lightweightHealthPingReturnsOk() {
        var res = healthPingController.ping();
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        assertThat(res.getBody()).containsEntry("status", "ok");
    }
}
