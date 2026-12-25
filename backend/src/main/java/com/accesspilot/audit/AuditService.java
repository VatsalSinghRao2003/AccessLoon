package com.accesspilot.audit;

import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class AuditService {
    private final AuditEventRepository repository;

    public AuditService(AuditEventRepository repository) {
        this.repository = repository;
    }

    public void log(UUID tenantId, UUID actorId, String actorEmail, String action,
                    String entityType, String entityId, String detailsJson) {
        String corrId = MDC.get("correlationId");
        repository.save(new AuditEvent(
                UUID.randomUUID(),
                tenantId,
                actorId,
                actorEmail,
                action,
                entityType,
                entityId,
                corrId != null ? corrId : UUID.randomUUID().toString(),
                detailsJson != null ? detailsJson : "{}"
        ));
    }
}
