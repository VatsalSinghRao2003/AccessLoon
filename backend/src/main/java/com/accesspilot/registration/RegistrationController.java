package com.accesspilot.registration;

import com.accesspilot.audit.AuditService;
import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserAccount;
import com.accesspilot.identity.UserAccountRepository;
import com.accesspilot.notification.NotificationService;
import com.accesspilot.registration.OneTimeToken.TokenType;
import com.accesspilot.registration.RegistrationRequest.Status;
import com.accesspilot.tenant.Tenant;
import com.accesspilot.tenant.TenantRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class RegistrationController {

    private final RegistrationRequestRepository registrationRepository;
    private final TenantRepository tenantRepository;
    private final UserAccountRepository userRepository;
    private final TokenService tokenService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public RegistrationController(RegistrationRequestRepository registrationRepository,
                                  TenantRepository tenantRepository,
                                  UserAccountRepository userRepository,
                                  TokenService tokenService,
                                  NotificationService notificationService,
                                  AuditService auditService,
                                  PasswordEncoder passwordEncoder) {
        this.registrationRepository = registrationRepository;
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.tokenService = tokenService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    public record CreateRegistrationPayload(
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(max = 80) String workspaceSlug,
            @Size(max = 100) String department,
            Role requestedRole,
            @NotBlank @Size(min = 10, max = 1000) String justification
    ) {}

    public record TokenPayload(@NotBlank String token) {}

    public record SetPasswordPayload(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 128) String password
    ) {}

    public record ForgotPasswordPayload(
            @NotBlank @Email String email,
            String workspaceSlug
    ) {}

    @PostMapping("/registrations")
    @Transactional
    public Map<String, Object> submitRegistration(@Valid @RequestBody CreateRegistrationPayload payload) {
        Tenant tenant = tenantRepository.findBySlugIgnoreCase(payload.workspaceSlug().trim())
                .orElseThrow(() -> new IllegalArgumentException("Workspace not found. Check the workspace identifier."));
        String email = payload.email().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByTenantIdAndEmailIgnoreCase(tenant.getId(), email)) {
            throw new IllegalStateException("An account with this email already exists in this workspace.");
        }
        if (registrationRepository.existsByTenantIdAndEmailIgnoreCaseAndStatusIn(
                tenant.getId(), email, List.of(Status.PENDING_EMAIL_VERIFICATION, Status.PENDING_APPROVAL, Status.APPROVED_PENDING_ACTIVATION))) {
            throw new IllegalStateException("A pending registration request already exists for this email.");
        }

        // Requested role is a preference ONLY; PLATFORM_OWNER cannot be self-requested
        Role requestedRole = payload.requestedRole() != null ? payload.requestedRole() : Role.EMPLOYEE;
        if (requestedRole == Role.PLATFORM_OWNER) {
            requestedRole = Role.EMPLOYEE;
        }

        RegistrationRequest reg = registrationRepository.save(new RegistrationRequest(
                UUID.randomUUID(), tenant.getId(), tenant.getSlug(),
                payload.fullName().trim(), email,
                payload.department() != null ? payload.department().trim() : "",
                requestedRole, payload.justification().trim()
        ));

        String rawVerifyToken = tokenService.issueToken(
                tenant.getId(), reg.getId(), TokenType.EMAIL_VERIFICATION, Duration.ofHours(24));
        String verifyUrl = notificationService.getPublicUrl() + "/?verifyToken=" + rawVerifyToken;

        notificationService.sendTemplatedEmail(
                tenant.getId(),
                "reg-received-" + reg.getId(),
                "ACCOUNT_REQUEST_RECEIVED",
                email,
                Map.of(
                        "workspace", tenant.getName(),
                        "requestedRole", requestedRole.name(),
                        "status", Status.PENDING_EMAIL_VERIFICATION.name(),
                        "actionLabel", "Verify Email Address",
                        "actionUrl", verifyUrl
                )
        );

        auditService.log(tenant.getId(), reg.getId(), email, "REGISTRATION_SUBMITTED",
                "REGISTRATION_REQUEST", reg.getId().toString(),
                "{\"requestedRole\":\"" + requestedRole.name() + "\"}");

        return Map.of(
                "id", reg.getId(),
                "status", reg.getStatus().name(),
                "message", "Registration received. Check your email to verify ownership before administrator review."
        );
    }

    @PostMapping("/registrations/verify-email")
    @Transactional
    public Map<String, Object> verifyEmail(@Valid @RequestBody TokenPayload payload) {
        OneTimeToken tok = tokenService.consumeToken(payload.token(), TokenType.EMAIL_VERIFICATION);
        RegistrationRequest reg = registrationRepository.findByIdAndTenantId(tok.getTargetId(), tok.getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Registration request not found."));
        if (reg.getStatus() != Status.PENDING_EMAIL_VERIFICATION) {
            throw new IllegalStateException("This registration request is no longer awaiting email verification.");
        }

        reg.setEmailVerifiedAt(Instant.now());
        reg.setStatus(Status.PENDING_APPROVAL);
        registrationRepository.save(reg);

        Tenant tenant = tenantRepository.findById(reg.getTenantId()).orElse(null);
        String workspaceName = tenant != null ? tenant.getName() : reg.getTenantSlug();

        // Notify authorized tenant administrators (POLICY_ADMIN or PLATFORM_OWNER)
        List<UserAccount> admins = userRepository.findByTenantIdOrderByDisplayNameAsc(reg.getTenantId()).stream()
                .filter(u -> u.isActive() && (u.getRole() == Role.PLATFORM_OWNER || u.getRole() == Role.POLICY_ADMIN))
                .toList();
        for (UserAccount admin : admins) {
            notificationService.createInApp(
                    reg.getTenantId(), admin.getId(), "ACCOUNT_APPROVAL_REQUIRED",
                    "New account approval required",
                    reg.getFullName() + " (" + reg.getEmail() + ") verified their email and awaits review.",
                    "admin-accounts", reg.getId().toString()
            );
            notificationService.sendTemplatedEmail(
                    reg.getTenantId(),
                    "reg-admin-notify-" + reg.getId() + "-" + admin.getId(),
                    "ACCOUNT_APPROVAL_REQUIRED",
                    admin.getEmail(),
                    Map.of(
                            "applicantName", reg.getFullName(),
                            "applicantEmail", reg.getEmail(),
                            "workspace", workspaceName,
                            "department", reg.getDepartment() != null ? reg.getDepartment() : "—",
                            "requestedRole", reg.getRequestedRole().name()
                    )
            );
        }

        auditService.log(reg.getTenantId(), reg.getId(), reg.getEmail(), "REGISTRATION_EMAIL_VERIFIED",
                "REGISTRATION_REQUEST", reg.getId().toString(), "{}");

        return Map.of(
                "id", reg.getId(),
                "status", reg.getStatus().name(),
                "message", "Email verified. Your request is now pending administrator approval."
        );
    }

    @PostMapping("/registrations/activate")
    @Transactional
    public Map<String, Object> activateAccount(@Valid @RequestBody SetPasswordPayload payload) {
        OneTimeToken tok = tokenService.consumeToken(payload.token(), TokenType.ACCOUNT_ACTIVATION);
        RegistrationRequest reg = registrationRepository.findByIdAndTenantId(tok.getTargetId(), tok.getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Registration request not found."));
        if (reg.getStatus() != Status.APPROVED_PENDING_ACTIVATION) {
            throw new IllegalStateException("This registration is not awaiting activation.");
        }
        if (userRepository.existsByTenantIdAndEmailIgnoreCase(reg.getTenantId(), reg.getEmail())) {
            throw new IllegalStateException("An account for this email already exists.");
        }

        Role finalRole = reg.getApprovedRole() != null ? reg.getApprovedRole() : Role.EMPLOYEE;
        UserAccount user = userRepository.save(new UserAccount(
                UUID.randomUUID(),
                reg.getTenantId(),
                reg.getEmail(),
                passwordEncoder.encode(payload.password()),
                reg.getFullName(),
                reg.getDepartment(),
                finalRole.name().replace('_', ' '),
                finalRole,
                null,
                true
        ));

        reg.setCreatedUserId(user.getId());
        reg.setStatus(Status.ACTIVE);
        registrationRepository.save(reg);

        Tenant tenant = tenantRepository.findById(reg.getTenantId()).orElse(null);
        notificationService.sendTemplatedEmail(
                reg.getTenantId(),
                "reg-activated-" + reg.getId(),
                "ACCOUNT_ACTIVATED",
                user.getEmail(),
                Map.of(
                        "workspace", tenant != null ? tenant.getName() : reg.getTenantSlug(),
                        "approvedRole", finalRole.name()
                )
        );

        auditService.log(reg.getTenantId(), user.getId(), user.getEmail(), "ACCOUNT_ACTIVATED",
                "USER_ACCOUNT", user.getId().toString(),
                "{\"role\":\"" + finalRole.name() + "\"}");

        return Map.of(
                "status", "ACTIVE",
                "email", user.getEmail(),
                "workspaceSlug", reg.getTenantSlug(),
                "message", "Account activated! You can now sign in with your new password."
        );
    }

    @PostMapping("/auth/forgot-password")
    @Transactional
    public Map<String, Object> forgotPassword(@Valid @RequestBody ForgotPasswordPayload payload) {
        // Generic response always prevents account enumeration
        String email = payload.email().trim().toLowerCase(Locale.ROOT);
        Optional<UserAccount> userOpt;
        if (payload.workspaceSlug() != null && !payload.workspaceSlug().isBlank()) {
            userOpt = tenantRepository.findBySlugIgnoreCase(payload.workspaceSlug().trim())
                    .flatMap(t -> userRepository.findByTenantIdAndEmailIgnoreCase(t.getId(), email));
        } else {
            userOpt = userRepository.findByEmailIgnoreCase(email);
        }

        if (userOpt.isPresent() && userOpt.get().isActive()) {
            UserAccount user = userOpt.get();
            String rawReset = tokenService.issueToken(
                    user.getTenantId(), user.getId(), TokenType.PASSWORD_RESET, Duration.ofMinutes(60));
            String resetUrl = notificationService.getPublicUrl() + "/?resetToken=" + rawReset;
            notificationService.sendTemplatedEmail(
                    user.getTenantId(),
                    "pw-reset-" + UUID.randomUUID(),
                    "PASSWORD_RESET",
                    user.getEmail(),
                    Map.of("actionUrl", resetUrl, "expiry", "60 minutes")
            );
            auditService.log(user.getTenantId(), user.getId(), user.getEmail(), "PASSWORD_RESET_REQUESTED",
                    "USER_ACCOUNT", user.getId().toString(), "{}");
        }

        return Map.of("message", "If an active account matches that email, a password reset link has been sent.");
    }

    @PostMapping("/auth/reset-password")
    @Transactional
    public Map<String, Object> resetPassword(@Valid @RequestBody SetPasswordPayload payload) {
        OneTimeToken tok = tokenService.consumeToken(payload.token(), TokenType.PASSWORD_RESET);
        UserAccount user = userRepository.findByIdAndTenantId(tok.getTargetId(), tok.getTenantId())
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired token."));
        if (!user.isActive()) {
            throw new IllegalStateException("This account is currently suspended.");
        }
        user.setPasswordHash(passwordEncoder.encode(payload.password()));
        userRepository.save(user);

        auditService.log(user.getTenantId(), user.getId(), user.getEmail(), "PASSWORD_RESET_COMPLETED",
                "USER_ACCOUNT", user.getId().toString(), "{}");

        return Map.of("status", "ok", "message", "Password updated successfully. You can now sign in.");
    }
}
