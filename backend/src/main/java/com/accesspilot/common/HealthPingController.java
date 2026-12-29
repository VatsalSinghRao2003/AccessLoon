package com.accesspilot.common;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Ultra-lightweight public ping endpoint with zero database access.
 * Ideal for external keep-alive monitors and frontend warm-up pings
 * so Render Free tier wakes quickly without consuming DB connections.
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthPingController {

    @GetMapping("/ping")
    public ResponseEntity<Map<String, Object>> ping() {
        return ResponseEntity.ok(Map.of(
                "status", "ok",
                "service", "accessloom",
                "timestamp", Instant.now().toString()
        ));
    }
}
