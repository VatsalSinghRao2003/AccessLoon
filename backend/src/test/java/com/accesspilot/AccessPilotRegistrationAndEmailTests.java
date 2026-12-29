package com.accesspilot;

import com.accesspilot.identity.AuthController;
import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserAccount;
import com.accesspilot.identity.UserAccountRepository;
import com.accesspilot.identity.UserPrincipal;
import com.accesspilot.notification.NotificationOutboxRepository;
import com.accesspilot.notification.NotificationRepository;
import com.accesspilot.registration.*;
import com.accesspilot.tenant.Tenant;
import com.accesspilot.tenant.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("dev")
class AccessPilotRegistrationAndEmailTests {

    @Autowired private RegistrationController registrationController;
    @Autowired private AdminAccountController adminAccountController;
    @Autowired private AuthController authController;
    @Autowired private TokenService tokenService;
    @Autowired private OneTimeTokenRepository tokenRepository;
    @Autowired private NotificationOutboxRepository outboxRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserAccountRepository userRepository;

    private UserPrincipal adminPrincipal() {
        Tenant t = tenantRepository.findBySlugIgnoreCase("northstar").orElseThrow();
        UserAccount u = userRepository.findByTenantIdAndEmailIgnoreCase(t.getId(), "taylor.admin@example.test").orElseThrow();
        return new UserPrincipal(u.getId(), t.getId(), t.getSlug(), u.getEmail(), u.getDisplayName(), u.getDepartment(), u.getRole());
    }

    private void authenticate(UserPrincipal p) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(p, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + p.role().name()))));
    }

    @Test
    void fullRegistrationVerifyApproveActivateAndSuspendFlow() {
        String email = "newuser." + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
        Tenant tenant = tenantRepository.findBySlugIgnoreCase("northstar").orElseThrow();

        // 1. Submit registration requesting PLATFORM_OWNER (must be downgraded to EMPLOYEE preference!)
        Map<String, Object> submitted = registrationController.submitRegistration(
                new RegistrationController.CreateRegistrationPayload(
                        "Priya Nair", email, "northstar", "Security",
                        Role.PLATFORM_OWNER, "Need read-only governance portal access for Q1 audit."
                ));
        UUID regId = (UUID) submitted.get("id");
        assertThat(submitted.get("status")).isEqualTo("PENDING_EMAIL_VERIFICATION");

        // Verify email outbox persisted idempotently with safe hash-only tokens
        assertThat(outboxRepository.existsByIdempotencyKey("reg-received-" + regId)).isTrue();

        // 2. Issue a fresh test verification token (raw token never stored in DB)
        String rawVerify = tokenService.issueToken(tenant.getId(), regId, OneTimeToken.TokenType.EMAIL_VERIFICATION, Duration.ofHours(1));
        assertThat(tokenRepository.findByTokenHashAndTokenType(rawVerify, OneTimeToken.TokenType.EMAIL_VERIFICATION)).isEmpty();
        assertThat(tokenRepository.findByTokenHashAndTokenType(TokenService.sha256(rawVerify), OneTimeToken.TokenType.EMAIL_VERIFICATION)).isPresent();

        Map<String, Object> verified = registrationController.verifyEmail(new RegistrationController.TokenPayload(rawVerify));
        assertThat(verified.get("status")).isEqualTo("PENDING_APPROVAL");

        // Replay verification token MUST fail
        assertThatThrownBy(() -> registrationController.verifyEmail(new RegistrationController.TokenPayload(rawVerify)))
                .isInstanceOf(IllegalArgumentException.class);

        // 3. Admin approves with MANAGER role (POLICY_ADMIN cannot assign PLATFORM_OWNER)
        UserPrincipal admin = adminPrincipal();
        authenticate(admin);
        assertThatThrownBy(() -> adminAccountController.approve(admin, regId, new AdminAccountController.ApprovePayload(Role.PLATFORM_OWNER)))
                .isInstanceOf(AccessDeniedException.class);

        Map<String, Object> approved = adminAccountController.approve(admin, regId, new AdminAccountController.ApprovePayload(Role.MANAGER));
        assertThat(approved.get("status")).isEqualTo("APPROVED_PENDING_ACTIVATION");
        assertThat(approved.get("approvedRole")).isEqualTo("MANAGER");

        // Duplicate approval MUST fail
        assertThatThrownBy(() -> adminAccountController.approve(admin, regId, new AdminAccountController.ApprovePayload(Role.EMPLOYEE)))
                .isInstanceOf(IllegalStateException.class);

        // Admin received in-app notification
        assertThat(notificationRepository.countByTenantIdAndUserIdAndReadAtIsNull(tenant.getId(), admin.userId())).isGreaterThan(0);

        // 4. User activates account with single-use token
        String rawActivate = tokenService.issueToken(tenant.getId(), regId, OneTimeToken.TokenType.ACCOUNT_ACTIVATION, Duration.ofHours(1));
        Map<String, Object> activated = registrationController.activateAccount(
                new RegistrationController.SetPasswordPayload(rawActivate, "StrongPass#2026"));
        assertThat(activated.get("status")).isEqualTo("ACTIVE");

        // User can now log in
        var auth = authController.login(new AuthController.LoginRequest(email, "StrongPass#2026", "northstar"));
        assertThat(auth.user().role()).isEqualTo(Role.MANAGER);

        // 5. Suspending user blocks future login
        adminAccountController.updateUserStatus(admin, auth.user().userId(), new AdminAccountController.UpdateUserStatusPayload(false));
        assertThatThrownBy(() -> authController.login(new AuthController.LoginRequest(email, "StrongPass#2026", "northstar")))
                .isInstanceOf(BadCredentialsException.class);
    }
}
