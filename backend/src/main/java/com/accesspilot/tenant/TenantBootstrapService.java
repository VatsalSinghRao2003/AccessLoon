package com.accesspilot.tenant;

import com.accesspilot.audit.AuditService;
import com.accesspilot.catalog.*;
import com.accesspilot.identity.*;
import com.accesspilot.ingestion.PolicyIngestionService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class TenantBootstrapService {

    public record OnboardingRequest(
            String companyName,
            String companySlug,
            String industry,
            String templateCode,
            String adminName,
            String adminEmail,
            String adminPassword
    ) {}

    public record OnboardingResult(Tenant tenant, UserAccount adminUser, String token) {}

    private final TenantRepository tenantRepository;
    private final UserAccountRepository userRepository;
    private final ManagedApplicationRepository appRepository;
    private final AccessRoleRepository roleRepository;
    private final RoleConflictRuleRepository conflictRuleRepository;
    private final EmployeeGrantRepository grantRepository;
    private final PolicyIngestionService ingestionService;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService auditService;

    public TenantBootstrapService(TenantRepository tenantRepository,
                                  UserAccountRepository userRepository,
                                  ManagedApplicationRepository appRepository,
                                  AccessRoleRepository roleRepository,
                                  RoleConflictRuleRepository conflictRuleRepository,
                                  EmployeeGrantRepository grantRepository,
                                  PolicyIngestionService ingestionService,
                                  PasswordEncoder passwordEncoder,
                                  JwtService jwtService,
                                  AuditService auditService) {
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.appRepository = appRepository;
        this.roleRepository = roleRepository;
        this.conflictRuleRepository = conflictRuleRepository;
        this.grantRepository = grantRepository;
        this.ingestionService = ingestionService;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    @Transactional
    public OnboardingResult onboardCompany(OnboardingRequest req) {
        String slug = normalizeSlug(req.companySlug() != null && !req.companySlug().isBlank()
                ? req.companySlug() : req.companyName());
        if (tenantRepository.existsBySlugIgnoreCase(slug)) {
            throw new IllegalStateException("Company workspace slug '" + slug + "' already exists. Choose a different slug.");
        }
        String template = req.templateCode() != null ? req.templateCode().toUpperCase() : "BLANK_CUSTOM";
        Tenant tenant = new Tenant(UUID.randomUUID(), slug, req.companyName().trim(),
                req.industry() != null ? req.industry().trim() : "Technology", template, true);
        tenantRepository.save(tenant);

        UserAccount admin = new UserAccount(
                UUID.randomUUID(), tenant.getId(), req.adminEmail().trim().toLowerCase(),
                passwordEncoder.encode(req.adminPassword()), req.adminName().trim(),
                "Security", "Policy Administrator", Role.POLICY_ADMIN, null, true
        );
        userRepository.save(admin);

        // Apply optional starter template so any company is productive immediately
        switch (template) {
            case "FINTECH_ENTERPRISE" -> applyFintechTemplate(tenant.getId(), admin);
            case "HEALTHCARE_HIPAA" -> applyHealthcareTemplate(tenant.getId(), admin);
            case "SAAS_STARTUP" -> applySaasTemplate(tenant.getId(), admin);
            default -> {
                // BLANK_CUSTOM: company uploads its own policies, apps, roles, and SoD rules
            }
        }

        auditService.log(tenant.getId(), admin.getId(), admin.getEmail(),
                "TENANT_ONBOARDED", "TENANT", tenant.getId().toString(),
                "{\"slug\":\"" + slug + "\",\"template\":\"" + template + "\"}");

        UserPrincipal principal = new UserPrincipal(
                admin.getId(), tenant.getId(), tenant.getSlug(), admin.getEmail(),
                admin.getDisplayName(), admin.getDepartment(), admin.getRole()
        );
        return new OnboardingResult(tenant, admin, jwtService.generateToken(principal));
    }

    public void applyFintechTemplate(UUID tenantId, UserAccount admin) {
        ManagedApplication erp = appRepository.save(new ManagedApplication(UUID.randomUUID(), tenantId, "ERP_FIN", "FinCore ERP", "Finance", "Vendor onboarding, AP invoices, and treasury payments."));
        ManagedApplication bi = appRepository.save(new ManagedApplication(UUID.randomUUID(), tenantId, "BI_ANALYTICS", "Pulse BI Analytics", "Analytics", "Executive dashboards and financial reporting."));
        ManagedApplication cloud = appRepository.save(new ManagedApplication(UUID.randomUUID(), tenantId, "CLOUD_IAM", "Cloud Infra Console", "Infrastructure", "Production Kubernetes, databases, and IAM policies."));

        AccessRole biViewer = roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, bi.getId(), "BI_REPORT_VIEWER", "BI Report Viewer", "Read-only access to standard departmental dashboards.", AccessRole.Sensitivity.LOW, "", 365, false));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, erp.getId(), "ERP_VENDOR_CREATE", "ERP Vendor Creator", "Create and modify supplier/vendor master records.", AccessRole.Sensitivity.HIGH, "Finance,Procurement", 90, true));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, erp.getId(), "ERP_PAYMENT_APPROVE", "ERP Payment Approver", "Approve outbound vendor wire and ACH payments.", AccessRole.Sensitivity.CRITICAL, "Finance", 60, true));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, cloud.getId(), "PROD_ADMIN", "Production Admin", "Full administrative access to production cloud workloads.", AccessRole.Sensitivity.CRITICAL, "Engineering,Security", 30, true));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, cloud.getId(), "PROD_DEPLOY", "Production Deployer", "Deploy release artifacts to production clusters.", AccessRole.Sensitivity.HIGH, "Engineering", 90, true));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, cloud.getId(), "AUDIT_LOG_ADMIN", "Audit Log Admin", "Modify retention and export controls for security audit logs.", AccessRole.Sensitivity.CRITICAL, "Security", 30, true));

        conflictRuleRepository.save(new RoleConflictRule(UUID.randomUUID(), tenantId, "SOD-FIN-001", "ERP_VENDOR_CREATE", "ERP_PAYMENT_APPROVE", "CRITICAL",
                "Segregation of duties violation: same employee cannot create vendors and approve payments to them.",
                "Reject request or revoke ERP_VENDOR_CREATE before granting ERP_PAYMENT_APPROVE."));
        conflictRuleRepository.save(new RoleConflictRule(UUID.randomUUID(), tenantId, "SOD-ENG-002", "PROD_DEPLOY", "AUDIT_LOG_ADMIN", "CRITICAL",
                "Users who deploy to production must not control audit log retention or deletion.",
                "Require independent Security Reviewer ownership of audit logging."));
        conflictRuleRepository.save(new RoleConflictRule(UUID.randomUUID(), tenantId, "SOD-SEC-003", "PROD_ADMIN", "ERP_PAYMENT_APPROVE", "HIGH",
                "Combining production infrastructure admin with payment approval creates elevated fraud risk.",
                "Escalate to Security Committee for explicit exception approval."));

        ingestionService.ingestText(tenantId, admin.getId(), admin.getEmail(),
                "Enterprise Access Control & Segregation of Duties Policy", "IAM", "v2.1", "ERP_FIN",
                "access-control-sod-v2.1.md",
                """
                # 1. General Access Principles
                All employees must follow least-privilege access. Standard LOW sensitivity roles such as BI_REPORT_VIEWER require manager approval only and may be granted for up to 365 days.

                # 2. Financial Segregation of Duties (SOD-FIN-001)
                No individual may simultaneously hold ERP_VENDOR_CREATE and ERP_PAYMENT_APPROVE on FinCore ERP. Creating vendor records and approving outbound payments represents a CRITICAL segregation of duties conflict designed to prevent fraudulent disbursements. Security Reviewer sign-off is mandatory for any ERP_FIN role.

                # 3. Privileged & Temporary Access Duration
                CRITICAL roles (ERP_PAYMENT_APPROVE, PROD_ADMIN, AUDIT_LOG_ADMIN) require both Manager and Security Reviewer approval. Maximum grant duration is 60 days for ERP_PAYMENT_APPROVE and 30 days for PROD_ADMIN. Extensions require fresh justification and evidence.
                """);

        ingestionService.ingestText(tenantId, admin.getId(), admin.getEmail(),
                "Cloud Infrastructure & Audit Integrity Standard", "Cloud Security", "v1.4", "CLOUD_IAM",
                "cloud-audit-standard-v1.4.md",
                """
                # 1. Production Administrative Access
                PROD_ADMIN access is strictly restricted to Engineering and Security departments. Cross-department requests must be escalated to Security Review. AI recommendations are advisory only; automated provisioning is prohibited.

                # 2. Audit Log Independence (SOD-ENG-002)
                Personnel holding PROD_DEPLOY permissions must never be granted AUDIT_LOG_ADMIN rights to preserve tamper-evident change tracking and SOC 2 audit readiness.

                # 3. Incident Response Access
                Temporary emergency access requires a valid incident ticket reference and automatic revocation review after 7 days.
                """);

        // Ensure biViewer is referenced cleanly
        if (biViewer != null) {
            grantRepository.save(new EmployeeGrant(UUID.randomUUID(), tenantId, admin.getId(), biViewer.getId(), biViewer.getCode(), true));
        }
    }

    private void applyHealthcareTemplate(UUID tenantId, UserAccount admin) {
        ManagedApplication ehr = appRepository.save(new ManagedApplication(UUID.randomUUID(), tenantId, "EHR_CORE", "MedVault EHR", "Clinical", "Patient electronic health records and billing."));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, ehr.getId(), "EHR_CLINICAL_VIEW", "Clinical Record Viewer", "Read-only clinical record access for authorized staff.", AccessRole.Sensitivity.HIGH, "Clinical,Nursing", 90, true));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, ehr.getId(), "EHR_BILLING_EXPORT", "PHI Billing Exporter", "Export patient billing datasets.", AccessRole.Sensitivity.CRITICAL, "Finance,Billing", 30, true));
        conflictRuleRepository.save(new RoleConflictRule(UUID.randomUUID(), tenantId, "SOD-HIPAA-001", "EHR_CLINICAL_VIEW", "EHR_BILLING_EXPORT", "CRITICAL",
                "Minimum-necessary HIPAA separation between clinical record viewing and bulk PHI billing export.",
                "Require Privacy Officer & Security Reviewer sign-off."));
        ingestionService.ingestText(tenantId, admin.getId(), admin.getEmail(),
                "HIPAA Minimum Necessary Access Policy", "Compliance", "v1.0", "EHR_CORE",
                "hipaa-access-policy-v1.0.md",
                """
                # 1. Minimum Necessary Rule
                Access to Protected Health Information (PHI) in MedVault EHR must be restricted to the minimum necessary for job duties.

                # 2. Clinical vs Billing Separation (SOD-HIPAA-001)
                Users holding EHR_CLINICAL_VIEW may not hold EHR_BILLING_EXPORT without documented exception from Security Review and Privacy Officer.
                """);
    }

    private void applySaasTemplate(UUID tenantId, UserAccount admin) {
        ManagedApplication crm = appRepository.save(new ManagedApplication(UUID.randomUUID(), tenantId, "CRM_APP", "Orbit CRM", "Sales", "Customer pipelines and billing accounts."));
        ManagedApplication git = appRepository.save(new ManagedApplication(UUID.randomUUID(), tenantId, "CODE_REPO", "GitHub Org", "Engineering", "Source code repositories and CI/CD secrets."));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, crm.getId(), "CRM_READ", "CRM Viewer", "Read-only customer pipeline visibility.", AccessRole.Sensitivity.LOW, "", 365, false));
        roleRepository.save(new AccessRole(UUID.randomUUID(), tenantId, git.getId(), "REPO_PROD_SECRETS", "Prod Secrets Manager", "Read/write CI/CD production secrets.", AccessRole.Sensitivity.CRITICAL, "Engineering,Security", 30, true));
        ingestionService.ingestText(tenantId, admin.getId(), admin.getEmail(),
                "SaaS Least Privilege Access Guide", "IAM", "v1.0", "CODE_REPO",
                "saas-access-guide-v1.0.md",
                """
                # 1. Standard SaaS Access
                Low-sensitivity roles like CRM_READ require manager approval.

                # 2. Production Secrets
                REPO_PROD_SECRETS requires Security Review and justification tied to an active release or incident, capped at 30 days.
                """);
    }

    private String normalizeSlug(String raw) {
        String s = raw == null ? "company" : raw.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return s.isBlank() ? "company-" + UUID.randomUUID().toString().substring(0, 6) : s;
    }
}
