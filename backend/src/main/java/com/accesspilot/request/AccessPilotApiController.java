package com.accesspilot.request;

import com.accesspilot.approval.ApprovalDecision;
import com.accesspilot.approval.ApprovalDecisionRepository;
import com.accesspilot.audit.AuditEvent;
import com.accesspilot.audit.AuditEventRepository;
import com.accesspilot.audit.AuditService;
import com.accesspilot.catalog.*;
import com.accesspilot.copilot.AiEvaluationService;
import com.accesspilot.copilot.PolicyAgentService;
import com.accesspilot.identity.*;
import com.accesspilot.ingestion.PolicyIngestionService;
import com.accesspilot.policy.*;
import com.accesspilot.retrieval.HybridRetrievalService;
import com.accesspilot.risk.RiskBand;
import tools.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;

@RestController
@RequestMapping("/api/v1")
public class AccessPilotApiController {

    private final AccessRequestRepository requestRepository;
    private final ApprovalDecisionRepository decisionRepository;
    private final UserAccountRepository userRepository;
    private final ManagedApplicationRepository appRepository;
    private final AccessRoleRepository roleRepository;
    private final RoleConflictRuleRepository conflictRuleRepository;
    private final EmployeeGrantRepository grantRepository;
    private final PolicyDocumentRepository policyDocumentRepository;
    private final PolicyIngestionService ingestionService;
    private final HybridRetrievalService retrievalService;
    private final PolicyAgentService agentService;
    private final AiEvaluationService evaluationService;
    private final AuditEventRepository auditEventRepository;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    public AccessPilotApiController(AccessRequestRepository requestRepository,
                                    ApprovalDecisionRepository decisionRepository,
                                    UserAccountRepository userRepository,
                                    ManagedApplicationRepository appRepository,
                                    AccessRoleRepository roleRepository,
                                    RoleConflictRuleRepository conflictRuleRepository,
                                    EmployeeGrantRepository grantRepository,
                                    PolicyDocumentRepository policyDocumentRepository,
                                    PolicyIngestionService ingestionService,
                                    HybridRetrievalService retrievalService,
                                    PolicyAgentService agentService,
                                    AiEvaluationService evaluationService,
                                    AuditEventRepository auditEventRepository,
                                    AuditService auditService,
                                    PasswordEncoder passwordEncoder,
                                    ObjectMapper objectMapper) {
        this.requestRepository = requestRepository;
        this.decisionRepository = decisionRepository;
        this.userRepository = userRepository;
        this.appRepository = appRepository;
        this.roleRepository = roleRepository;
        this.conflictRuleRepository = conflictRuleRepository;
        this.grantRepository = grantRepository;
        this.policyDocumentRepository = policyDocumentRepository;
        this.ingestionService = ingestionService;
        this.retrievalService = retrievalService;
        this.agentService = agentService;
        this.evaluationService = evaluationService;
        this.auditEventRepository = auditEventRepository;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
        this.objectMapper = objectMapper;
    }

    // ---------- Analytics ----------
    @GetMapping("/analytics")
    public Map<String, Object> analytics(@AuthenticationPrincipal UserPrincipal p) {
        UUID t = p.tenantId();
        List<AccessRequest> all = (p.role() == Role.EMPLOYEE)
                ? requestRepository.findByTenantIdAndRequesterIdOrderByCreatedAtDesc(t, p.userId())
                : requestRepository.findByTenantIdOrderByCreatedAtDesc(t);
        long pending = all.stream().filter(r -> r.getStatus() == RequestStatus.PENDING_MANAGER || r.getStatus() == RequestStatus.PENDING_SECURITY).count();
        long highOrCritical = all.stream().filter(r -> r.getRiskBand() == RiskBand.HIGH || r.getRiskBand() == RiskBand.CRITICAL).count();
        long injections = all.stream().filter(AccessRequest::isInjectionDetected).count();
        long approved = all.stream().filter(r -> r.getStatus() == RequestStatus.APPROVED).count();
        long rejected = all.stream().filter(r -> r.getStatus() == RequestStatus.REJECTED).count();
        List<PolicyDocument> docs = policyDocumentRepository.findByTenantIdOrderByCreatedAtDesc(t);
        long activePolicies = docs.stream().filter(d -> d.getStatus() == PolicyStatus.ACTIVE).count();
        int totalChunks = docs.stream().mapToInt(PolicyDocument::getChunkCount).sum();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalRequests", all.size());
        out.put("pendingRequests", pending);
        out.put("approvedCount", approved);
        out.put("rejectedCount", rejected);
        out.put("activePolicies", activePolicies);
        out.put("applicationsCount", appRepository.findByTenantIdOrderByNameAsc(t).size());
        out.put("rolesCount", roleRepository.findByTenantIdOrderByNameAsc(t).size());
        if (p.role() != Role.EMPLOYEE) {
            out.put("highOrCriticalRisk", highOrCritical);
            out.put("injectionsBlocked", injections);
            out.put("totalKnowledgeChunks", totalChunks);
            out.put("sodRulesCount", conflictRuleRepository.findByTenantIdAndEnabledTrue(t).size());
        } else {
            out.put("highOrCriticalRisk", 0);
            out.put("injectionsBlocked", 0);
            out.put("totalKnowledgeChunks", 0);
            out.put("sodRulesCount", 0);
        }
        return out;
    }

    // ---------- Access Requests ----------
    public record CreateAccessRequestPayload(
            UUID targetUserId,
            @NotNull UUID applicationId,
            @NotNull UUID accessRoleId,
            @NotBlank String justification,
            @Min(1) @Max(730) int durationDays,
            String ticketReference
    ) {}

    public record DecisionPayload(
            @NotBlank String decision, // APPROVE | REJECT | NEEDS_INFORMATION
            @NotBlank String reason,
            String aiHelpful
    ) {}

    @GetMapping("/access-requests")
    public List<Map<String, Object>> listRequests(@AuthenticationPrincipal UserPrincipal p) {
        List<AccessRequest> list = (p.role() == Role.EMPLOYEE)
                ? requestRepository.findByTenantIdAndRequesterIdOrderByCreatedAtDesc(p.tenantId(), p.userId())
                : requestRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId());
        Map<UUID, UserAccount> users = userMap(p.tenantId());
        Map<UUID, ManagedApplication> apps = appMap(p.tenantId());
        Map<UUID, AccessRole> roles = roleMap(p.tenantId());
        return list.stream().map(r -> toRequestDto(r, users, apps, roles, false)).toList();
    }

    @GetMapping("/access-requests/{id}")
    public Map<String, Object> getRequest(@AuthenticationPrincipal UserPrincipal p, @PathVariable UUID id) {
        AccessRequest req = requestRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Access request not found."));
        if (p.role() == Role.EMPLOYEE && !req.getRequesterId().equals(p.userId()) && !req.getTargetUserId().equals(p.userId())) {
            throw new AccessDeniedException("You cannot view another employee's access request.");
        }
        Map<String, Object> dto = toRequestDto(req, userMap(p.tenantId()), appMap(p.tenantId()), roleMap(p.tenantId()), true);
        // Server-side RBAC: hide internal agent traces & raw guardrail diagnostics from EMPLOYEE
        if (p.role() == Role.EMPLOYEE && dto.get("evaluation") instanceof Map<?, ?> evalMap) {
            Map<String, Object> redacted = new LinkedHashMap<>();
            evalMap.forEach((k, v) -> redacted.put(String.valueOf(k), v));
            redacted.put("trace", List.of());
            dto.put("evaluation", redacted);
        }
        dto.put("decisions", decisionRepository.findByTenantIdAndRequestIdOrderByCreatedAtAsc(p.tenantId(), id));
        return dto;
    }

    @PostMapping("/access-requests")
    @Transactional
    public Map<String, Object> submitRequest(@AuthenticationPrincipal UserPrincipal p,
                                             @Valid @RequestBody CreateAccessRequestPayload payload) {
        UUID targetId = payload.targetUserId() != null ? payload.targetUserId() : p.userId();
        UserAccount target = userRepository.findByIdAndTenantId(targetId, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Target employee not found in this workspace."));
        ManagedApplication app = appRepository.findById(payload.applicationId())
                .filter(a -> a.getTenantId().equals(p.tenantId()))
                .orElseThrow(() -> new IllegalArgumentException("Application not found in this workspace."));
        AccessRole role = roleRepository.findByIdAndTenantId(payload.accessRoleId(), p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Access role not found in this workspace."));

        if (requestRepository.existsByTenantIdAndTargetUserIdAndAccessRoleIdAndStatusIn(
                p.tenantId(), targetId, role.getId(),
                List.of(RequestStatus.SUBMITTED, RequestStatus.PENDING_MANAGER, RequestStatus.PENDING_SECURITY))) {
            throw new IllegalStateException("An active pending request already exists for this employee and role.");
        }

        AccessRequest req = new AccessRequest(
                UUID.randomUUID(), p.tenantId(), p.userId(), targetId, app.getId(), role.getId(),
                payload.justification().trim(), payload.durationDays(), payload.ticketReference()
        );

        PolicyAgentService.AgentEvaluationResult eval = agentService.evaluateRequest(
                p.tenantId(), target, app, role, req.getJustification(), req.getDurationDays());
        req.setRiskBand(eval.riskAssessment().riskBand());
        req.setRiskScore(eval.riskAssessment().riskScore());
        req.setManagerApprovalRequired(eval.riskAssessment().managerApprovalRequired());
        req.setSecurityApprovalRequired(eval.riskAssessment().securityApprovalRequired());
        req.setInjectionDetected(eval.guardrails().injectionDetected());
        req.setPiiRedacted(eval.guardrails().piiRedacted());
        req.setSuggestedOutcome(eval.suggestedOutcome());
        req.setStatus(eval.riskAssessment().securityApprovalRequired()
                ? RequestStatus.PENDING_SECURITY : RequestStatus.PENDING_MANAGER);
        try {
            req.setEvaluationJson(objectMapper.writeValueAsString(eval));
        } catch (Exception ignored) {
            req.setEvaluationJson("{}");
        }
        requestRepository.save(req);

        auditService.log(p.tenantId(), p.userId(), p.email(), "ACCESS_REQUEST_SUBMITTED",
                "ACCESS_REQUEST", req.getId().toString(),
                String.format("{\"role\":\"%s\",\"riskBand\":\"%s\",\"riskScore\":%d,\"injectionDetected\":%s}",
                        role.getCode(), req.getRiskBand(), req.getRiskScore(), req.isInjectionDetected()));

        return toRequestDto(req, userMap(p.tenantId()), appMap(p.tenantId()), roleMap(p.tenantId()), true);
    }

    @PostMapping("/access-requests/{id}/decision")
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER','SECURITY_REVIEWER','POLICY_ADMIN')")
    public Map<String, Object> decide(@AuthenticationPrincipal UserPrincipal p,
                                      @PathVariable UUID id,
                                      @Valid @RequestBody DecisionPayload payload) {
        AccessRequest req = requestRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Access request not found."));
        // Strict invariant: NEVER allow self-approval
        if (req.getRequesterId().equals(p.userId()) || req.getTargetUserId().equals(p.userId())) {
            throw new AccessDeniedException("Self-approval is strictly prohibited by policy.");
        }
        if (req.getStatus() == RequestStatus.APPROVED || req.getStatus() == RequestStatus.REJECTED || req.getStatus() == RequestStatus.WITHDRAWN) {
            throw new IllegalStateException("This request has already reached terminal state " + req.getStatus() + ".");
        }
        String action = payload.decision().toUpperCase(Locale.ROOT);
        if (req.isSecurityApprovalRequired() && "APPROVE".equals(action)
                && p.role() != Role.SECURITY_REVIEWER && p.role() != Role.POLICY_ADMIN) {
            throw new AccessDeniedException("This HIGH/CRITICAL request requires SECURITY_REVIEWER approval.");
        }

        RequestStatus newStatus = switch (action) {
            case "APPROVE" -> RequestStatus.APPROVED;
            case "REJECT" -> RequestStatus.REJECTED;
            case "NEEDS_INFORMATION" -> RequestStatus.NEEDS_INFORMATION;
            default -> throw new IllegalArgumentException("Invalid decision. Use APPROVE, REJECT, or NEEDS_INFORMATION.");
        };
        req.setStatus(newStatus);
        requestRepository.save(req);

        ApprovalDecision decision = decisionRepository.save(new ApprovalDecision(
                UUID.randomUUID(), p.tenantId(), req.getId(), p.userId(), p.email(),
                p.role().name(), action, payload.reason().trim(), payload.aiHelpful()
        ));

        auditService.log(p.tenantId(), p.userId(), p.email(), "ACCESS_REQUEST_" + action,
                "ACCESS_REQUEST", req.getId().toString(),
                "{\"decision\":\"" + action + "\",\"role\":\"" + p.role() + "\"}");

        Map<String, Object> out = toRequestDto(req, userMap(p.tenantId()), appMap(p.tenantId()), roleMap(p.tenantId()), true);
        out.put("latestDecision", decision);
        out.put("decisions", decisionRepository.findByTenantIdAndRequestIdOrderByCreatedAtAsc(p.tenantId(), id));
        return out;
    }

    // ---------- Knowledge Base / Policies ----------
    public record TextPolicyPayload(
            @NotBlank String title,
            @NotBlank String category,
            @NotBlank String versionLabel,
            String applicationCode,
            @NotBlank String content
    ) {}

    @GetMapping("/policies")
    public List<PolicyDocument> listPolicies(@AuthenticationPrincipal UserPrincipal p) {
        return policyDocumentRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId());
    }

    @PostMapping("/policies/upload")
    @PreAuthorize("hasAnyRole('POLICY_ADMIN','SECURITY_REVIEWER')")
    public PolicyDocument uploadPolicy(@AuthenticationPrincipal UserPrincipal p,
                                       @RequestParam("title") String title,
                                       @RequestParam("category") String category,
                                       @RequestParam(value = "versionLabel", defaultValue = "v1.0") String versionLabel,
                                       @RequestParam(value = "applicationCode", required = false) String applicationCode,
                                       @RequestParam("file") MultipartFile file) {
        return ingestionService.ingestFile(p.tenantId(), p.userId(), p.email(), title, category, versionLabel, applicationCode, file);
    }

    @PostMapping("/policies/text")
    @PreAuthorize("hasAnyRole('POLICY_ADMIN','SECURITY_REVIEWER')")
    public PolicyDocument createTextPolicy(@AuthenticationPrincipal UserPrincipal p,
                                           @Valid @RequestBody TextPolicyPayload payload) {
        return ingestionService.ingestText(p.tenantId(), p.userId(), p.email(),
                payload.title(), payload.category(), payload.versionLabel(),
                payload.applicationCode(), payload.title().toLowerCase().replaceAll("[^a-z0-9]+", "-") + ".md",
                payload.content());
    }

    @PostMapping("/policies/{id}/archive")
    @PreAuthorize("hasAnyRole('POLICY_ADMIN','SECURITY_REVIEWER')")
    public PolicyDocument archivePolicy(@AuthenticationPrincipal UserPrincipal p, @PathVariable UUID id) {
        PolicyDocument doc = policyDocumentRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Policy document not found."));
        doc.setStatus(PolicyStatus.ARCHIVED);
        policyDocumentRepository.save(doc);
        retrievalService.evictTenant(p.tenantId());
        auditService.log(p.tenantId(), p.userId(), p.email(), "POLICY_ARCHIVED", "POLICY_DOCUMENT", doc.getId().toString(), "{}");
        return doc;
    }

    @GetMapping("/policies/search")
    public List<HybridRetrievalService.RetrievedChunk> searchKb(@AuthenticationPrincipal UserPrincipal p,
                                                                @RequestParam("q") String query,
                                                                @RequestParam(value = "app", required = false) String appCode) {
        return retrievalService.search(p.tenantId(), query, appCode, 6);
    }

    // ---------- Catalog & Users (Any-Company Plug & Play) ----------
    public record CreateAppPayload(@NotBlank String code, @NotBlank String name, String category, String description) {}
    public record CreateRolePayload(@NotNull UUID applicationId, @NotBlank String code, @NotBlank String name,
                                    String description, @NotNull AccessRole.Sensitivity sensitivity,
                                    String allowedDepartments, int maxDurationDays, boolean requiresSecurityApproval) {}
    public record CreateSodRulePayload(@NotBlank String ruleCode, @NotBlank String roleCodeA, @NotBlank String roleCodeB,
                                       @NotBlank String severity, @NotBlank String description, String controlGuidance) {}
    public record CreateUserPayload(@NotBlank @Email String email, @NotBlank String displayName, String department,
                                    String jobTitle, @NotNull Role role, @NotBlank String password) {}
    public record CreateGrantPayload(@NotNull UUID userId, @NotNull UUID accessRoleId) {}

    @GetMapping("/catalog/applications")
    public List<ManagedApplication> listApps(@AuthenticationPrincipal UserPrincipal p) {
        return appRepository.findByTenantIdOrderByNameAsc(p.tenantId());
    }

    @PostMapping("/catalog/applications")
    @PreAuthorize("hasRole('POLICY_ADMIN')")
    public ManagedApplication createApp(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody CreateAppPayload payload) {
        ManagedApplication app = appRepository.save(new ManagedApplication(
                UUID.randomUUID(), p.tenantId(), payload.code(), payload.name(), payload.category(), payload.description()));
        auditService.log(p.tenantId(), p.userId(), p.email(), "APPLICATION_CREATED", "APPLICATION", app.getId().toString(),
                "{\"code\":\"" + app.getCode() + "\"}");
        return app;
    }

    @GetMapping("/catalog/roles")
    public List<AccessRole> listRoles(@AuthenticationPrincipal UserPrincipal p) {
        return roleRepository.findByTenantIdOrderByNameAsc(p.tenantId());
    }

    @PostMapping("/catalog/roles")
    @PreAuthorize("hasRole('POLICY_ADMIN')")
    public AccessRole createRole(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody CreateRolePayload payload) {
        AccessRole role = roleRepository.save(new AccessRole(
                UUID.randomUUID(), p.tenantId(), payload.applicationId(), payload.code(), payload.name(),
                payload.description(), payload.sensitivity(), payload.allowedDepartments(),
                payload.maxDurationDays() > 0 ? payload.maxDurationDays() : 90, payload.requiresSecurityApproval()));
        auditService.log(p.tenantId(), p.userId(), p.email(), "ROLE_CREATED", "ACCESS_ROLE", role.getId().toString(),
                "{\"code\":\"" + role.getCode() + "\"}");
        return role;
    }

    @GetMapping("/catalog/sod-rules")
    @PreAuthorize("hasAnyRole('POLICY_ADMIN','SECURITY_REVIEWER','AUDITOR')")
    public List<RoleConflictRule> listSodRules(@AuthenticationPrincipal UserPrincipal p) {
        return conflictRuleRepository.findByTenantIdOrderByRuleCodeAsc(p.tenantId());
    }

    @PostMapping("/catalog/sod-rules")
    @PreAuthorize("hasAnyRole('POLICY_ADMIN','SECURITY_REVIEWER')")
    public RoleConflictRule createSodRule(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody CreateSodRulePayload payload) {
        RoleConflictRule rule = conflictRuleRepository.save(new RoleConflictRule(
                UUID.randomUUID(), p.tenantId(), payload.ruleCode(), payload.roleCodeA(), payload.roleCodeB(),
                payload.severity(), payload.description(), payload.controlGuidance()));
        auditService.log(p.tenantId(), p.userId(), p.email(), "SOD_RULE_CREATED", "SOD_RULE", rule.getId().toString(),
                "{\"ruleCode\":\"" + rule.getRuleCode() + "\"}");
        return rule;
    }

    @GetMapping("/catalog/users")
    @PreAuthorize("hasAnyRole('POLICY_ADMIN','SECURITY_REVIEWER','MANAGER','AUDITOR')")
    public List<Map<String, Object>> listUsers(@AuthenticationPrincipal UserPrincipal p) {
        List<EmployeeGrant> allGrants = grantRepository.findByTenantIdAndActiveTrue(p.tenantId());
        Map<UUID, List<String>> grantsByUser = new HashMap<>();
        for (EmployeeGrant g : allGrants) {
            grantsByUser.computeIfAbsent(g.getUserId(), k -> new ArrayList<>()).add(g.getRoleCode());
        }
        return userRepository.findByTenantIdOrderByDisplayNameAsc(p.tenantId()).stream().map(u -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("email", u.getEmail());
            m.put("displayName", u.getDisplayName());
            m.put("department", u.getDepartment());
            m.put("jobTitle", u.getJobTitle());
            m.put("role", u.getRole().name());
            m.put("activeGrants", grantsByUser.getOrDefault(u.getId(), List.of()));
            return m;
        }).toList();
    }

    @PostMapping("/catalog/users")
    @PreAuthorize("hasRole('POLICY_ADMIN')")
    public Map<String, Object> createUser(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody CreateUserPayload payload) {
        if (userRepository.existsByTenantIdAndEmailIgnoreCase(p.tenantId(), payload.email())) {
            throw new IllegalStateException("User with that email already exists in this workspace.");
        }
        UserAccount u = userRepository.save(new UserAccount(
                UUID.randomUUID(), p.tenantId(), payload.email(), passwordEncoder.encode(payload.password()),
                payload.displayName(), payload.department(), payload.jobTitle(), payload.role(), null, true));
        return Map.of("id", u.getId(), "email", u.getEmail(), "displayName", u.getDisplayName(), "role", u.getRole().name());
    }

    @PostMapping("/catalog/grants")
    @PreAuthorize("hasRole('POLICY_ADMIN')")
    public EmployeeGrant addSimulatedGrant(@AuthenticationPrincipal UserPrincipal p, @Valid @RequestBody CreateGrantPayload payload) {
        AccessRole role = roleRepository.findByIdAndTenantId(payload.accessRoleId(), p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Role not found."));
        return grantRepository.save(new EmployeeGrant(UUID.randomUUID(), p.tenantId(), payload.userId(), role.getId(), role.getCode(), true));
    }

    // ---------- Audit, Pagination, Exports & AI Evaluation ----------
    @GetMapping("/access-requests/paged")
    public Map<String, Object> listRequestsPaged(@AuthenticationPrincipal UserPrincipal p,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        PageRequest pr = PageRequest.of(safePage, safeSize);
        Page<AccessRequest> result = (p.role() == Role.EMPLOYEE)
                ? requestRepository.findByTenantIdAndRequesterIdOrderByCreatedAtDesc(p.tenantId(), p.userId(), pr)
                : requestRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId(), pr);
        Map<UUID, UserAccount> users = userMap(p.tenantId());
        Map<UUID, ManagedApplication> apps = appMap(p.tenantId());
        Map<UUID, AccessRole> roles = roleMap(p.tenantId());
        return Map.of(
                "items", result.getContent().stream().map(r -> toRequestDto(r, users, apps, roles, false)).toList(),
                "page", result.getNumber(),
                "size", result.getSize(),
                "totalElements", result.getTotalElements(),
                "totalPages", result.getTotalPages()
        );
    }

    @GetMapping("/audit-events/paged")
    @PreAuthorize("hasAnyRole('AUDITOR','POLICY_ADMIN','SECURITY_REVIEWER')")
    public Map<String, Object> auditEventsPaged(@AuthenticationPrincipal UserPrincipal p,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(200, Math.max(1, size));
        Page<AuditEvent> result = auditEventRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId(), PageRequest.of(safePage, safeSize));
        return Map.of(
                "items", result.getContent(),
                "page", result.getNumber(),
                "size", result.getSize(),
                "totalElements", result.getTotalElements(),
                "totalPages", result.getTotalPages()
        );
    }

    @GetMapping("/audit-events/export.csv")
    @PreAuthorize("hasAnyRole('AUDITOR','POLICY_ADMIN','SECURITY_REVIEWER')")
    public ResponseEntity<String> exportAuditCsv(@AuthenticationPrincipal UserPrincipal p) {
        List<AuditEvent> events = auditEventRepository.findTop200ByTenantIdOrderByCreatedAtDesc(p.tenantId());
        StringBuilder csv = new StringBuilder("timestamp,actor_email,action,entity_type,entity_id,correlation_id\n");
        for (AuditEvent e : events) {
            csv.append(csvCell(e.getCreatedAt().toString())).append(',')
                    .append(csvCell(e.getActorEmail())).append(',')
                    .append(csvCell(e.getAction())).append(',')
                    .append(csvCell(e.getEntityType())).append(',')
                    .append(csvCell(e.getEntityId())).append(',')
                    .append(csvCell(e.getCorrelationId())).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"accesspilot-audit.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.toString());
    }

    @GetMapping("/access-requests/export.csv")
    @PreAuthorize("hasAnyRole('AUDITOR','POLICY_ADMIN','SECURITY_REVIEWER','MANAGER')")
    public ResponseEntity<String> exportRequestsCsv(@AuthenticationPrincipal UserPrincipal p) {
        List<AccessRequest> all = requestRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId());
        Map<UUID, UserAccount> users = userMap(p.tenantId());
        Map<UUID, AccessRole> roles = roleMap(p.tenantId());
        StringBuilder csv = new StringBuilder("id,created_at,target_name,role_code,duration_days,risk_band,risk_score,status,injection_detected\n");
        for (AccessRequest r : all) {
            UserAccount u = users.get(r.getTargetUserId());
            AccessRole rl = roles.get(r.getAccessRoleId());
            csv.append(csvCell(r.getId().toString())).append(',')
                    .append(csvCell(r.getCreatedAt().toString())).append(',')
                    .append(csvCell(u != null ? u.getDisplayName() : "Unknown")).append(',')
                    .append(csvCell(rl != null ? rl.getCode() : "Unknown")).append(',')
                    .append(r.getDurationDays()).append(',')
                    .append(csvCell(r.getRiskBand().name())).append(',')
                    .append(r.getRiskScore()).append(',')
                    .append(csvCell(r.getStatus().name())).append(',')
                    .append(r.isInjectionDetected()).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"accesspilot-requests.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.toString());
    }

    private String csvCell(String raw) {
        if (raw == null) return "";
        String s = raw.replace("\r", " ").replace("\n", " ");
        // Neutralize spreadsheet formula injection
        if (!s.isEmpty() && (s.startsWith("=") || s.startsWith("+") || s.startsWith("-") || s.startsWith("@"))) {
            s = "'" + s;
        }
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    @GetMapping("/audit-events")
    @PreAuthorize("hasAnyRole('AUDITOR','POLICY_ADMIN','SECURITY_REVIEWER')")
    public List<AuditEvent> auditEvents(@AuthenticationPrincipal UserPrincipal p) {
        return auditEventRepository.findTop200ByTenantIdOrderByCreatedAtDesc(p.tenantId());
    }

    @PostMapping("/evaluation/run")
    @PreAuthorize("hasAnyRole('POLICY_ADMIN','SECURITY_REVIEWER','AUDITOR')")
    public AiEvaluationService.EvalReport runEvaluation(@AuthenticationPrincipal UserPrincipal p) {
        return evaluationService.runSuite(p.tenantId());
    }

    // ---------- Helpers ----------
    private Map<UUID, UserAccount> userMap(UUID tenantId) {
        Map<UUID, UserAccount> m = new HashMap<>();
        for (UserAccount u : userRepository.findByTenantIdOrderByDisplayNameAsc(tenantId)) m.put(u.getId(), u);
        return m;
    }

    private Map<UUID, ManagedApplication> appMap(UUID tenantId) {
        Map<UUID, ManagedApplication> m = new HashMap<>();
        for (ManagedApplication a : appRepository.findByTenantIdOrderByNameAsc(tenantId)) m.put(a.getId(), a);
        return m;
    }

    private Map<UUID, AccessRole> roleMap(UUID tenantId) {
        Map<UUID, AccessRole> m = new HashMap<>();
        for (AccessRole r : roleRepository.findByTenantIdOrderByNameAsc(tenantId)) m.put(r.getId(), r);
        return m;
    }

    private Map<String, Object> toRequestDto(AccessRequest r,
                                             Map<UUID, UserAccount> users,
                                             Map<UUID, ManagedApplication> apps,
                                             Map<UUID, AccessRole> roles,
                                             boolean includeEvaluation) {
        UserAccount reqUser = users.get(r.getRequesterId());
        UserAccount targetUser = users.get(r.getTargetUserId());
        ManagedApplication app = apps.get(r.getApplicationId());
        AccessRole role = roles.get(r.getAccessRoleId());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("requesterName", reqUser != null ? reqUser.getDisplayName() : "Unknown");
        m.put("requesterEmail", reqUser != null ? reqUser.getEmail() : "");
        m.put("targetName", targetUser != null ? targetUser.getDisplayName() : "Unknown");
        m.put("targetDepartment", targetUser != null ? targetUser.getDepartment() : "");
        m.put("applicationName", app != null ? app.getName() : "Unknown");
        m.put("applicationCode", app != null ? app.getCode() : "");
        m.put("roleName", role != null ? role.getName() : "Unknown");
        m.put("roleCode", role != null ? role.getCode() : "");
        m.put("justification", r.getJustification());
        m.put("durationDays", r.getDurationDays());
        m.put("ticketReference", r.getTicketReference());
        m.put("status", r.getStatus().name());
        m.put("riskBand", r.getRiskBand().name());
        m.put("riskScore", r.getRiskScore());
        m.put("securityApprovalRequired", r.isSecurityApprovalRequired());
        m.put("injectionDetected", r.isInjectionDetected());
        m.put("piiRedacted", r.isPiiRedacted());
        m.put("suggestedOutcome", r.getSuggestedOutcome());
        m.put("createdAt", r.getCreatedAt());
        if (includeEvaluation && r.getEvaluationJson() != null) {
            try {
                m.put("evaluation", objectMapper.readValue(r.getEvaluationJson(), Object.class));
            } catch (Exception ignored) {
                m.put("evaluation", null);
            }
        }
        return m;
    }
}
