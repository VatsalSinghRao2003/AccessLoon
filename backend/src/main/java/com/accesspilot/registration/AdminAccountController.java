package com.accesspilot.registration;

import com.accesspilot.audit.AuditService;
import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserAccount;
import com.accesspilot.identity.UserAccountRepository;
import com.accesspilot.identity.UserPrincipal;
import com.accesspilot.notification.NotificationService;
import com.accesspilot.registration.OneTimeToken.TokenType;
import com.accesspilot.registration.RegistrationRequest.Status;
import com.accesspilot.tenant.Tenant;
import com.accesspilot.tenant.TenantRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAnyRole('PLATFORM_OWNER','POLICY_ADMIN')")
public class AdminAccountController {

    private final RegistrationRequestRepository registrationRepository;
    private final UserAccountRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TokenService tokenService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public AdminAccountController(RegistrationRequestRepository registrationRepository,
                                  UserAccountRepository userRepository,
                                  TenantRepository tenantRepository,
                                  TokenService tokenService,
                                  NotificationService notificationService,
                                  AuditService auditService) {
        this.registrationRepository = registrationRepository;
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.tokenService = tokenService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    public record ApprovePayload(@NotNull Role approvedRole) {}
    public record RejectPayload(@NotBlank @Size(max = 600) String reason) {}
    public record UpdateUserStatusPayload(@NotNull Boolean active) {}
    public record UpdateUserRolePayload(@NotNull Role role) {}

    @GetMapping("/registrations")
    public List<Map<String, Object>> listRegistrations(@AuthenticationPrincipal UserPrincipal p) {
        return registrationRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId()).stream()
                .map(this::toRegDto)
                .toList();
    }

    @GetMapping("/registrations/{id}")
    public Map<String, Object> getRegistration(@AuthenticationPrincipal UserPrincipal p, @PathVariable UUID id) {
        RegistrationRequest reg = registrationRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Registration request not found."));
        return toRegDto(reg);
    }

    @PostMapping("/registrations/{id}/approve")
    @Transactional
    public Map<String, Object> approve(@AuthenticationPrincipal UserPrincipal p,
                                       @PathVariable UUID id,
                                       @Valid @RequestBody ApprovePayload payload) {
        RegistrationRequest reg = registrationRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Registration request not found."));
        if (reg.getEmail().equalsIgnoreCase(p.email())) {
            throw new AccessDeniedException("Self-approval of an account registration is strictly prohibited.");
        }
        if (reg.getStatus() != Status.PENDING_APPROVAL) {
            throw new IllegalStateException("Registration is not in PENDING_APPROVAL state (current: " + reg.getStatus() + ").");
        }
        if (payload.approvedRole() == Role.PLATFORM_OWNER && p.role() != Role.PLATFORM_OWNER) {
            throw new AccessDeniedException("Only a PLATFORM_OWNER may assign the PLATFORM_OWNER role.");
        }

        reg.setApprovedRole(payload.approvedRole());
        reg.setStatus(Status.APPROVED_PENDING_ACTIVATION);
        reg.setReviewedByUserId(p.userId());
        reg.setReviewedByEmail(p.email());
        reg.setReviewedAt(Instant.now());
        registrationRepository.save(reg);

        String rawActivation = tokenService.issueToken(
                reg.getTenantId(), reg.getId(), TokenType.ACCOUNT_ACTIVATION, Duration.ofHours(24));
        String activateUrl = notificationService.getPublicUrl() + "/?activateToken=" + rawActivation;

        Tenant tenant = tenantRepository.findById(reg.getTenantId()).orElse(null);
        notificationService.sendTemplatedEmail(
                reg.getTenantId(),
                "reg-approved-" + reg.getId(),
                "ACCOUNT_APPROVED",
                reg.getEmail(),
                Map.of(
                        "workspace", tenant != null ? tenant.getName() : reg.getTenantSlug(),
                        "approvedRole", payload.approvedRole().name(),
                        "actionUrl", activateUrl,
                        "expiry", "24 hours"
                )
        );

        auditService.log(p.tenantId(), p.userId(), p.email(), "REGISTRATION_APPROVED",
                "REGISTRATION_REQUEST", reg.getId().toString(),
                "{\"approvedRole\":\"" + payload.approvedRole().name() + "\"}");

        return toRegDto(reg);
    }

    @PostMapping("/registrations/{id}/reject")
    @Transactional
    public Map<String, Object> reject(@AuthenticationPrincipal UserPrincipal p,
                                      @PathVariable UUID id,
                                      @Valid @RequestBody RejectPayload payload) {
        RegistrationRequest reg = registrationRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Registration request not found."));
        if (reg.getStatus() != Status.PENDING_APPROVAL && reg.getStatus() != Status.PENDING_EMAIL_VERIFICATION) {
            throw new IllegalStateException("Cannot reject registration in state: " + reg.getStatus());
        }

        reg.setStatus(Status.REJECTED);
        reg.setRejectionReason(payload.reason().trim());
        reg.setReviewedByUserId(p.userId());
        reg.setReviewedByEmail(p.email());
        reg.setReviewedAt(Instant.now());
        registrationRepository.save(reg);

        Tenant tenant = tenantRepository.findById(reg.getTenantId()).orElse(null);
        notificationService.sendTemplatedEmail(
                reg.getTenantId(),
                "reg-rejected-" + reg.getId(),
                "ACCOUNT_REJECTED",
                reg.getEmail(),
                Map.of(
                        "workspace", tenant != null ? tenant.getName() : reg.getTenantSlug(),
                        "reason", reg.getRejectionReason()
                )
        );

        auditService.log(p.tenantId(), p.userId(), p.email(), "REGISTRATION_REJECTED",
                "REGISTRATION_REQUEST", reg.getId().toString(), "{}");

        return toRegDto(reg);
    }

    @GetMapping("/users")
    public List<Map<String, Object>> listUsers(@AuthenticationPrincipal UserPrincipal p) {
        return userRepository.findByTenantIdOrderByDisplayNameAsc(p.tenantId()).stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("email", u.getEmail());
            m.put("displayName", u.getDisplayName());
            m.put("department", u.getDepartment());
            m.put("jobTitle", u.getJobTitle());
            m.put("role", u.getRole().name());
            m.put("active", u.isActive());
            m.put("createdAt", u.getCreatedAt());
            return m;
        }).toList();
    }

    @PatchMapping("/users/{id}/status")
    @Transactional
    public Map<String, Object> updateUserStatus(@AuthenticationPrincipal UserPrincipal p,
                                                @PathVariable UUID id,
                                                @Valid @RequestBody UpdateUserStatusPayload payload) {
        if (id.equals(p.userId())) {
            throw new AccessDeniedException("You cannot suspend or deactivate your own account.");
        }
        UserAccount target = userRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
        if (target.getRole() == Role.PLATFORM_OWNER && p.role() != Role.PLATFORM_OWNER) {
            throw new AccessDeniedException("Only a PLATFORM_OWNER can modify a PLATFORM_OWNER account.");
        }
        target.setActive(payload.active());
        userRepository.save(target);

        if (!payload.active()) {
            Tenant tenant = tenantRepository.findById(p.tenantId()).orElse(null);
            notificationService.sendTemplatedEmail(
                    p.tenantId(),
                    "user-suspended-" + id + "-" + Instant.now().getEpochSecond(),
                    "ACCOUNT_SUSPENDED",
                    target.getEmail(),
                    Map.of("workspace", tenant != null ? tenant.getName() : p.tenantSlug())
            );
        }

        auditService.log(p.tenantId(), p.userId(), p.email(),
                payload.active() ? "USER_REACTIVATED" : "USER_SUSPENDED",
                "USER_ACCOUNT", target.getId().toString(),
                "{\"active\":" + payload.active() + "}");

        return Map.of("id", target.getId(), "active", target.isActive());
    }

    @PatchMapping("/users/{id}/role")
    @Transactional
    public Map<String, Object> updateUserRole(@AuthenticationPrincipal UserPrincipal p,
                                              @PathVariable UUID id,
                                              @Valid @RequestBody UpdateUserRolePayload payload) {
        if (id.equals(p.userId())) {
            throw new AccessDeniedException("You cannot modify your own role.");
        }
        UserAccount target = userRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
        if ((payload.role() == Role.PLATFORM_OWNER || target.getRole() == Role.PLATFORM_OWNER)
                && p.role() != Role.PLATFORM_OWNER) {
            throw new AccessDeniedException("Only a PLATFORM_OWNER may assign or modify PLATFORM_OWNER roles.");
        }
        Role oldRole = target.getRole();
        target.setRole(payload.role());
        userRepository.save(target);

        Tenant tenant = tenantRepository.findById(p.tenantId()).orElse(null);
        notificationService.createInApp(
                p.tenantId(), target.getId(), "ROLE_CHANGED",
                "Your role was updated",
                "Your role changed from " + oldRole + " to " + payload.role() + ".",
                "overview", target.getId().toString()
        );
        notificationService.sendTemplatedEmail(
                p.tenantId(),
                "role-changed-" + id + "-" + Instant.now().getEpochSecond(),
                "ROLE_CHANGED",
                target.getEmail(),
                Map.of(
                        "workspace", tenant != null ? tenant.getName() : p.tenantSlug(),
                        "newRole", payload.role().name()
                )
        );

        auditService.log(p.tenantId(), p.userId(), p.email(), "USER_ROLE_CHANGED",
                "USER_ACCOUNT", target.getId().toString(),
                "{\"from\":\"" + oldRole + "\",\"to\":\"" + payload.role() + "\"}");

        return Map.of("id", target.getId(), "role", target.getRole().name());
    }

    private Map<String, Object> toRegDto(RegistrationRequest r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("tenantSlug", r.getTenantSlug());
        m.put("fullName", r.getFullName());
        m.put("email", r.getEmail());
        m.put("department", r.getDepartment());
        m.put("requestedRole", r.getRequestedRole().name());
        m.put("approvedRole", r.getApprovedRole() != null ? r.getApprovedRole().name() : null);
        m.put("justification", r.getJustification());
        m.put("status", r.getStatus().name());
        m.put("emailVerifiedAt", r.getEmailVerifiedAt());
        m.put("reviewedByEmail", r.getReviewedByEmail());
        m.put("rejectionReason", r.getRejectionReason());
        m.put("reviewedAt", r.getReviewedAt());
        m.put("createdAt", r.getCreatedAt());
        return m;
    }
}
