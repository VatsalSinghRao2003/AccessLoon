package com.accesspilot.identity;

import com.accesspilot.tenant.Tenant;
import com.accesspilot.tenant.TenantRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            String tenantSlug
    ) {}

    public record AuthResponse(String token, UserPrincipal user, String companyName) {}

    private final UserAccountRepository userRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final org.springframework.core.env.Environment env;

    public AuthController(UserAccountRepository userRepository,
                          TenantRepository tenantRepository,
                          PasswordEncoder passwordEncoder,
                          JwtService jwtService,
                          org.springframework.core.env.Environment env) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.env = env;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        UserAccount user;
        Tenant tenant;
        if (req.tenantSlug() != null && !req.tenantSlug().isBlank()) {
            tenant = tenantRepository.findBySlugIgnoreCase(req.tenantSlug().trim())
                    .orElseThrow(() -> new IllegalArgumentException("Company workspace not found."));
            user = userRepository.findByTenantIdAndEmailIgnoreCase(tenant.getId(), req.email().trim())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid email or password."));
        } else {
            user = userRepository.findByEmailIgnoreCase(req.email().trim())
                    .orElseThrow(() -> new IllegalArgumentException("Invalid email or password."));
            tenant = tenantRepository.findById(user.getTenantId())
                    .orElseThrow(() -> new IllegalArgumentException("Company workspace not found."));
        }
        if (!user.isActive() || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new org.springframework.security.authentication.BadCredentialsException("Invalid email or password.");
        }
        UserPrincipal principal = new UserPrincipal(
                user.getId(), tenant.getId(), tenant.getSlug(), user.getEmail(),
                user.getDisplayName(), user.getDepartment(), user.getRole()
        );
        return new AuthResponse(jwtService.generateToken(principal), principal, tenant.getName());
    }

    @GetMapping("/demo-accounts")
    public List<Map<String, String>> demoAccounts() {
        boolean isProd = java.util.Arrays.stream(env.getActiveProfiles())
                .anyMatch(p -> p.equalsIgnoreCase("prod") || p.equalsIgnoreCase("postgres"));
        if (isProd) {
            return List.of();
        }
        return List.of(
                Map.of("email", "alex.employee@example.test", "role", "EMPLOYEE", "name", "Alex Sharma", "desc", "Submit access requests & view blast radius"),
                Map.of("email", "morgan.manager@example.test", "role", "MANAGER", "name", "Morgan Rivera", "desc", "Approve standard departmental requests"),
                Map.of("email", "sam.security@example.test", "role", "SECURITY_REVIEWER", "name", "Sam Patel", "desc", "Review high-risk, SoD & injection-flagged requests"),
                Map.of("email", "taylor.admin@example.test", "role", "POLICY_ADMIN", "name", "Taylor Chen", "desc", "Upload policies, manage apps, roles & SoD rules"),
                Map.of("email", "audit.viewer@example.test", "role", "AUDITOR", "name", "Jordan Lee", "desc", "Read-only audit trail & AI evaluation scorecard")
        );
    }

    @PostMapping("/logout")
    public Map<String, Object> logout() {
        return Map.of("status", "logged_out");
    }

    @GetMapping("/me")
    public Map<String, Object> me(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Not authenticated.");
        }
        Tenant tenant = tenantRepository.findById(principal.tenantId()).orElseThrow();
        return Map.of("user", principal, "companyName", tenant.getName(), "industry", tenant.getIndustry());
    }
}
