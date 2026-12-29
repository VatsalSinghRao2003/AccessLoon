package com.accesspilot.incident;

import com.accesspilot.audit.AuditService;
import com.accesspilot.identity.Role;
import com.accesspilot.identity.UserPrincipal;
import com.accesspilot.incident.SecurityIncident.IncidentCategory;
import com.accesspilot.incident.SecurityIncident.IncidentStatus;
import com.accesspilot.risk.RiskBand;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.util.*;

@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    private final SecurityIncidentRepository incidentRepository;
    private final IncidentAiAnalyzerService analyzerService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public IncidentController(SecurityIncidentRepository incidentRepository,
                              IncidentAiAnalyzerService analyzerService,
                              AuditService auditService,
                              ObjectMapper objectMapper) {
        this.incidentRepository = incidentRepository;
        this.analyzerService = analyzerService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public record CreateIncidentPayload(
            @NotBlank @Size(max = 180) String title,
            IncidentCategory category,
            RiskBand severity,
            @NotBlank @Size(max = 4000) String description,
            UUID relatedRequestId
    ) {}

    public record AnalyzeTextPayload(
            @Size(max = 180) String title,
            @NotBlank @Size(max = 4000) String description
    ) {}

    public record UpdateStatusPayload(
            @NotBlank String status,
            @Size(max = 1000) String resolutionNote
    ) {}

    @GetMapping("/ai-brief")
    public IncidentAiAnalyzerService.RoleBrief roleBrief(@AuthenticationPrincipal UserPrincipal p) {
        return analyzerService.buildRoleBrief(p);
    }

    @GetMapping
    public List<Map<String, Object>> list(@AuthenticationPrincipal UserPrincipal p) {
        List<SecurityIncident> items = (p.role() == Role.EMPLOYEE)
                ? incidentRepository.findByTenantIdAndReporterIdOrderByCreatedAtDesc(p.tenantId(), p.userId())
                : incidentRepository.findByTenantIdOrderByCreatedAtDesc(p.tenantId());
        return items.stream().map(this::toDto).toList();
    }

    @GetMapping("/{id}")
    public Map<String, Object> getOne(@AuthenticationPrincipal UserPrincipal p, @PathVariable UUID id) {
        SecurityIncident inc = incidentRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Incident not found."));
        if (p.role() == Role.EMPLOYEE && !inc.getReporterId().equals(p.userId())) {
            throw new AccessDeniedException("You cannot view another employee's incident.");
        }
        return toDto(inc);
    }

    @PostMapping("/analyze-text")
    public IncidentAiAnalyzerService.IncidentAnalysis analyzeText(@AuthenticationPrincipal UserPrincipal p,
                                                                  @Valid @RequestBody AnalyzeTextPayload payload) {
        return analyzerService.analyze(p.tenantId(), payload.title(), payload.description(), null, null);
    }

    @PostMapping
    @Transactional
    public Map<String, Object> create(@AuthenticationPrincipal UserPrincipal p,
                                      @Valid @RequestBody CreateIncidentPayload payload) {
        IncidentCategory cat = payload.category() != null ? payload.category() : IncidentCategory.SUSPICIOUS_ACTIVITY;
        RiskBand sev = payload.severity() != null ? payload.severity() : RiskBand.MEDIUM;

        IncidentAiAnalyzerService.IncidentAnalysis analysis = analyzerService.analyze(
                p.tenantId(), payload.title(), payload.description(), cat, sev);

        RiskBand effectiveSeverity;
        try {
            effectiveSeverity = RiskBand.valueOf(analysis.recommendedSeverity());
        } catch (Exception ignored) {
            effectiveSeverity = sev;
        }

        SecurityIncident inc = new SecurityIncident(
                UUID.randomUUID(), p.tenantId(), p.userId(), p.email(),
                payload.title().trim(), cat, effectiveSeverity,
                payload.description().trim(), payload.relatedRequestId()
        );
        inc.setAiRiskScore(analysis.riskScore());
        inc.setInjectionDetected(analysis.injectionDetected());
        inc.setPiiRedacted(analysis.piiRedacted());
        try {
            inc.setAiAnalysisJson(objectMapper.writeValueAsString(analysis));
        } catch (Exception ignored) {
            inc.setAiAnalysisJson("{}");
        }
        incidentRepository.save(inc);

        auditService.log(p.tenantId(), p.userId(), p.email(), "INCIDENT_RAISED",
                "SECURITY_INCIDENT", inc.getId().toString(),
                String.format("{\"category\":\"%s\",\"severity\":\"%s\",\"aiRiskScore\":%d,\"injectionDetected\":%s}",
                        inc.getCategory(), inc.getSeverity(), inc.getAiRiskScore(), inc.isInjectionDetected()));

        return toDto(inc);
    }

    @PostMapping("/{id}/analyze")
    @Transactional
    public Map<String, Object> reanalyze(@AuthenticationPrincipal UserPrincipal p, @PathVariable UUID id) {
        SecurityIncident inc = incidentRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Incident not found."));
        if (p.role() == Role.EMPLOYEE && !inc.getReporterId().equals(p.userId())) {
            throw new AccessDeniedException("You cannot analyze another employee's incident.");
        }
        IncidentAiAnalyzerService.IncidentAnalysis analysis = analyzerService.analyze(
                p.tenantId(), inc.getTitle(), inc.getDescription(), inc.getCategory(), inc.getSeverity());
        inc.setAiRiskScore(analysis.riskScore());
        inc.setInjectionDetected(analysis.injectionDetected());
        inc.setPiiRedacted(analysis.piiRedacted());
        try {
            inc.setAiAnalysisJson(objectMapper.writeValueAsString(analysis));
        } catch (Exception ignored) {
            inc.setAiAnalysisJson("{}");
        }
        incidentRepository.save(inc);
        return toDto(inc);
    }

    @PostMapping("/{id}/status")
    @Transactional
    @PreAuthorize("hasAnyRole('MANAGER','SECURITY_REVIEWER','POLICY_ADMIN')")
    public Map<String, Object> updateStatus(@AuthenticationPrincipal UserPrincipal p,
                                            @PathVariable UUID id,
                                            @Valid @RequestBody UpdateStatusPayload payload) {
        SecurityIncident inc = incidentRepository.findByIdAndTenantId(id, p.tenantId())
                .orElseThrow(() -> new IllegalArgumentException("Incident not found."));

        if (inc.getSeverity() == RiskBand.CRITICAL && p.role() == Role.MANAGER) {
            throw new AccessDeniedException("CRITICAL incidents can only be updated by SECURITY_REVIEWER or POLICY_ADMIN.");
        }

        IncidentStatus newStatus;
        try {
            newStatus = IncidentStatus.valueOf(payload.status().trim().toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid status. Use OPEN, INVESTIGATING, MITIGATED, RESOLVED, or DISMISSED.");
        }

        inc.setStatus(newStatus);
        if (payload.resolutionNote() != null && !payload.resolutionNote().isBlank()) {
            inc.setResolutionNote(payload.resolutionNote().trim());
        }
        if (newStatus == IncidentStatus.RESOLVED || newStatus == IncidentStatus.MITIGATED || newStatus == IncidentStatus.DISMISSED) {
            inc.setResolvedByEmail(p.email());
        }
        incidentRepository.save(inc);

        auditService.log(p.tenantId(), p.userId(), p.email(), "INCIDENT_" + newStatus.name(),
                "SECURITY_INCIDENT", inc.getId().toString(),
                "{\"status\":\"" + newStatus.name() + "\",\"actorRole\":\"" + p.role().name() + "\"}");

        return toDto(inc);
    }

    private Map<String, Object> toDto(SecurityIncident inc) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", inc.getId());
        m.put("reporterEmail", inc.getReporterEmail());
        m.put("title", inc.getTitle());
        m.put("category", inc.getCategory().name());
        m.put("severity", inc.getSeverity().name());
        m.put("status", inc.getStatus().name());
        m.put("description", inc.getDescription());
        m.put("relatedRequestId", inc.getRelatedRequestId());
        m.put("aiRiskScore", inc.getAiRiskScore());
        m.put("injectionDetected", inc.isInjectionDetected());
        m.put("piiRedacted", inc.isPiiRedacted());
        m.put("resolutionNote", inc.getResolutionNote());
        m.put("resolvedByEmail", inc.getResolvedByEmail());
        m.put("createdAt", inc.getCreatedAt());
        m.put("updatedAt", inc.getUpdatedAt());
        if (inc.getAiAnalysisJson() != null && !inc.getAiAnalysisJson().isBlank()) {
            try {
                m.put("analysis", objectMapper.readValue(inc.getAiAnalysisJson(), Object.class));
            } catch (Exception ignored) {
                m.put("analysis", null);
            }
        }
        return m;
    }
}
