package com.accesspilot.notification;

import com.accesspilot.identity.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationRepository notificationRepository;

    public NotificationController(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal UserPrincipal p) {
        List<Notification> items = notificationRepository.findTop50ByTenantIdAndUserIdOrderByCreatedAtDesc(
                p.tenantId(), p.userId());
        long unread = notificationRepository.countByTenantIdAndUserIdAndReadAtIsNull(p.tenantId(), p.userId());
        return Map.of("items", items, "unreadCount", unread);
    }

    @PostMapping("/{id}/read")
    @Transactional
    public Map<String, Object> markRead(@AuthenticationPrincipal UserPrincipal p, @PathVariable UUID id) {
        Notification n = notificationRepository.findByIdAndTenantIdAndUserId(id, p.tenantId(), p.userId())
                .orElseThrow(() -> new IllegalArgumentException("Notification not found."));
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now());
            notificationRepository.save(n);
        }
        return Map.of("status", "ok", "id", id);
    }

    @PostMapping("/read-all")
    @Transactional
    public Map<String, Object> markAllRead(@AuthenticationPrincipal UserPrincipal p) {
        List<Notification> unread = notificationRepository.findByTenantIdAndUserIdAndReadAtIsNull(
                p.tenantId(), p.userId());
        Instant now = Instant.now();
        for (Notification n : unread) {
            n.setReadAt(now);
        }
        notificationRepository.saveAll(unread);
        return Map.of("status", "ok", "updated", unread.size());
    }
}
