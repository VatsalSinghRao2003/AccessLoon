package com.accesspilot.tenant;

import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserAccount;
import com.accesspilot.identity.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Controlled one-time Platform Owner bootstrap driven purely by environment variables.
 * Never prints passwords or secrets, refuses weak passwords, and is a no-op once
 * the target account already exists.
 */
@Component
public class PlatformAdminBootstrapRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformAdminBootstrapRunner.class);

    private final Environment env;
    private final TenantRepository tenantRepository;
    private final UserAccountRepository userRepository;
    private final TenantBootstrapService bootstrapService;
    private final PasswordEncoder passwordEncoder;

    public PlatformAdminBootstrapRunner(Environment env,
                                        TenantRepository tenantRepository,
                                        UserAccountRepository userRepository,
                                        TenantBootstrapService bootstrapService,
                                        PasswordEncoder passwordEncoder) {
        this.env = env;
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.bootstrapService = bootstrapService;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        String email = env.getProperty("PLATFORM_OWNER_EMAIL", "").trim();
        String password = env.getProperty("PLATFORM_OWNER_PASSWORD", "");
        String slug = env.getProperty("BOOTSTRAP_TENANT_SLUG", "accessloom").trim().toLowerCase();
        String companyName = env.getProperty("BOOTSTRAP_COMPANY_NAME", "AccessLoom Platform").trim();
        String displayName = env.getProperty("PLATFORM_OWNER_NAME", "Platform Owner").trim();

        if (email.isBlank() || password.isBlank()) {
            return;
        }
        if (password.length() < 12) {
            log.warn("PLATFORM_OWNER_PASSWORD is shorter than 12 characters; skipping bootstrap for safety.");
            return;
        }

        Tenant tenant = tenantRepository.findBySlugIgnoreCase(slug).orElseGet(() ->
                tenantRepository.save(new Tenant(
                        UUID.randomUUID(), slug, companyName, "Enterprise", "FINTECH_ENTERPRISE", true)));

        if (userRepository.existsByTenantIdAndEmailIgnoreCase(tenant.getId(), email)) {
            log.info("Platform owner account already exists in workspace '{}'; bootstrap skipped.", slug);
            return;
        }

        UserAccount owner = userRepository.save(new UserAccount(
                UUID.randomUUID(),
                tenant.getId(),
                email,
                passwordEncoder.encode(password),
                displayName,
                "Platform Administration",
                "Platform Owner",
                Role.PLATFORM_OWNER,
                null,
                true
        ));
        bootstrapService.applyFintechTemplate(tenant.getId(), owner);
        log.info("Bootstrapped PLATFORM_OWNER account in workspace '{}' (credentials not logged).", slug);
    }
}
