package com.accesspilot.tenant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/onboarding")
public class OnboardingController {

    public record RegisterCompanyPayload(
            @NotBlank String companyName,
            String companySlug,
            String industry,
            String templateCode,
            @NotBlank String adminName,
            @NotBlank @Email String adminEmail,
            @NotBlank @Size(min = 6, max = 100) String adminPassword
    ) {}

    private final TenantBootstrapService bootstrapService;

    public OnboardingController(TenantBootstrapService bootstrapService) {
        this.bootstrapService = bootstrapService;
    }

    @GetMapping("/templates")
    public List<Map<String, String>> templates() {
        return List.of(
                Map.of("code", "FINTECH_ENTERPRISE", "name", "Fintech Enterprise", "description", "Pre-loads ERP, BI, Cloud IAM apps, 3 SoD conflict rules, and 2 governance policy docs."),
                Map.of("code", "HEALTHCARE_HIPAA", "name", "Healthcare / HIPAA", "description", "Pre-loads EHR clinical vs billing export separation rules and HIPAA minimum-necessary policy."),
                Map.of("code", "SAAS_STARTUP", "name", "SaaS Startup", "description", "Pre-loads CRM and GitHub prod secrets controls with lightweight least-privilege policy."),
                Map.of("code", "BLANK_CUSTOM", "name", "Blank Custom Workspace", "description", "Start completely clean and upload your own company policies, apps, roles, and SoD rules.")
        );
    }

    @PostMapping("/register")
    public Map<String, Object> register(@Valid @RequestBody RegisterCompanyPayload payload) {
        var result = bootstrapService.onboardCompany(new TenantBootstrapService.OnboardingRequest(
                payload.companyName(),
                payload.companySlug(),
                payload.industry(),
                payload.templateCode(),
                payload.adminName(),
                payload.adminEmail(),
                payload.adminPassword()
        ));
        return Map.of(
                "token", result.token(),
                "companyName", result.tenant().getName(),
                "tenantSlug", result.tenant().getSlug(),
                "user", Map.of(
                        "userId", result.adminUser().getId(),
                        "tenantId", result.tenant().getId(),
                        "tenantSlug", result.tenant().getSlug(),
                        "email", result.adminUser().getEmail(),
                        "displayName", result.adminUser().getDisplayName(),
                        "department", result.adminUser().getDepartment(),
                        "role", result.adminUser().getRole().name()
                )
        );
    }
}
