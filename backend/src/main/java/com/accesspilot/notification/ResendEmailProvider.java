package com.accesspilot.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Transactional email provider using Resend HTTP API (Java 21 built-in HttpClient).
 * Automatically falls back to safe local preview logging when EMAIL_ENABLED is false
 * or RESEND_API_KEY is not configured. Never logs raw secrets or tokens.
 */
@Component
public class ResendEmailProvider implements EmailProvider {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailProvider.class);
    private static final String RESEND_ENDPOINT = "https://api.resend.com/emails";

    private final Environment env;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public ResendEmailProvider(Environment env, ObjectMapper objectMapper) {
        this.env = env;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public String providerName() {
        return isResendConfigured() ? "resend" : "local-preview";
    }

    private boolean isResendConfigured() {
        boolean enabled = Boolean.parseBoolean(env.getProperty("EMAIL_ENABLED", "false"));
        String apiKey = env.getProperty("RESEND_API_KEY", "").trim();
        return enabled && !apiKey.isBlank();
    }

    @Override
    public SendResult send(EmailMessage message) {
        if (!isResendConfigured()) {
            log.info("[LOCAL-EMAIL-PREVIEW] template/subject='{}' to='{}' idempotency='{}' (set EMAIL_ENABLED=true and RESEND_API_KEY for live delivery)",
                    message.subject(), maskEmail(message.to()), message.idempotencyKey());
            return new SendResult(true, "local-preview-" + message.idempotencyKey(), null);
        }

        String apiKey = env.getProperty("RESEND_API_KEY", "").trim();
        String from = env.getProperty("EMAIL_FROM", "AccessLoom <noreply@accessloom.app>").trim();
        String replyTo = env.getProperty("EMAIL_REPLY_TO", "").trim();

        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("from", from);
            body.put("to", List.of(message.to()));
            body.put("subject", message.subject());
            body.put("html", message.html());
            body.put("text", message.text());
            if (!replyTo.isBlank()) {
                body.put("reply_to", replyTo);
            }
            String json = objectMapper.writeValueAsString(body);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(RESEND_ENDPOINT))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("Idempotency-Key", message.idempotencyKey())
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                String msgId = "resend-ok";
                try {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> parsed = objectMapper.readValue(res.body(), Map.class);
                    if (parsed.get("id") != null) msgId = String.valueOf(parsed.get("id"));
                } catch (Exception ignored) {}
                return new SendResult(true, msgId, null);
            }
            return new SendResult(false, null, "Resend HTTP " + res.statusCode());
        } catch (Exception e) {
            log.warn("Email delivery failed via Resend (non-fatal): {}", e.getMessage());
            return new SendResult(false, null, e.getMessage());
        }
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String name = parts[0];
        String prefix = name.length() <= 2 ? "*" : name.substring(0, 2);
        return prefix + "***@" + parts[1];
    }
}
