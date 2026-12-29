package com.accesspilot.notification;

public interface EmailProvider {
    record EmailMessage(String to, String subject, String html, String text, String idempotencyKey) {}
    record SendResult(boolean sent, String providerMessageId, String error) {}

    SendResult send(EmailMessage message);
    String providerName();
}
