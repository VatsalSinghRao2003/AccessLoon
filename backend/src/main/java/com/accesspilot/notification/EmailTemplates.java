package com.accesspilot.notification;

import java.util.Map;

/**
 * Responsive AccessLoom teal-branded transactional email templates (HTML + plain-text fallback).
 * Never includes plaintext passwords or raw secret credentials.
 */
public final class EmailTemplates {

    public record RenderedEmail(String subject, String html, String text) {}

    private EmailTemplates() {}

    public static RenderedEmail render(String templateCode, Map<String, String> vars, String publicUrl) {
        String baseUrl = (publicUrl == null || publicUrl.isBlank()) ? "https://accessloom.vercel.app" : publicUrl.replaceAll("/$", "");
        return switch (templateCode) {
            case "ACCOUNT_REQUEST_RECEIVED" -> wrap(
                    "AccessLoom — Account Request Received",
                    "We received your account request",
                    "Your request to join <strong>" + esc(vars.get("workspace")) + "</strong> as <strong>" + esc(vars.get("requestedRole")) + "</strong> is currently <strong>" + esc(vars.get("status")) + "</strong>. "
                            + "Please verify your email address using the button below so an administrator can review it.",
                    vars.get("actionLabel") != null ? vars.get("actionLabel") : "Verify Email Address",
                    vars.get("actionUrl") != null ? vars.get("actionUrl") : baseUrl,
                    "What happens next: After email verification, an authorized administrator will review your request and assign your final role."
            );
            case "ACCOUNT_APPROVAL_REQUIRED" -> wrap(
                    "AccessLoom — New Account Approval Required",
                    "New account request pending review",
                    "<strong>" + esc(vars.get("applicantName")) + "</strong> (" + esc(vars.get("applicantEmail")) + ") requested access to <strong>" + esc(vars.get("workspace")) + "</strong>.<br/>"
                            + "Department: " + esc(vars.get("department")) + "<br/>"
                            + "Requested role (preference only): <strong>" + esc(vars.get("requestedRole")) + "</strong>",
                    "Review Account Request",
                    baseUrl + "/?tab=admin-accounts",
                    "Final role assignment is strictly controlled by authorized administrators."
            );
            case "ACCOUNT_APPROVED" -> wrap(
                    "AccessLoom — Your Account Is Approved",
                    "Set your password to activate your account",
                    "Your account for <strong>" + esc(vars.get("workspace")) + "</strong> has been approved with role <strong>" + esc(vars.get("approvedRole")) + "</strong>. "
                            + "Use the single-use link below to set your password and activate your account.",
                    "Activate Account & Set Password",
                    vars.get("actionUrl"),
                    "This activation link expires in " + esc(vars.getOrDefault("expiry", "24 hours")) + " and can only be used once. Never share this link."
            );
            case "ACCOUNT_REJECTED" -> wrap(
                    "AccessLoom — Account Request Update",
                    "Your account request was not approved",
                    "Your request for access to <strong>" + esc(vars.get("workspace")) + "</strong> was rejected.<br/>"
                            + "Reason: " + esc(vars.getOrDefault("reason", "Not approved by workspace administrator.")),
                    "Return to AccessLoom",
                    baseUrl,
                    "If you believe this was in error, contact your workspace administrator."
            );
            case "ACCOUNT_ACTIVATED" -> wrap(
                    "AccessLoom — Welcome! Your Account Is Active",
                    "Your AccessLoom account is ready",
                    "Your account in <strong>" + esc(vars.get("workspace")) + "</strong> is now active with role <strong>" + esc(vars.get("approvedRole")) + "</strong>.",
                    "Sign In to AccessLoom",
                    baseUrl,
                    "Security tip: Never share your password or approval links. Report suspicious activity via Raise Issue."
            );
            case "PASSWORD_RESET" -> wrap(
                    "AccessLoom — Password Reset Request",
                    "Reset your AccessLoom password",
                    "A password reset was requested for your account. Use the single-use link below to set a new password.",
                    "Reset Password",
                    vars.get("actionUrl"),
                    "This link expires in " + esc(vars.getOrDefault("expiry", "60 minutes")) + ". If you didn't request this, you can safely ignore this email."
            );
            case "ACCESS_REQUEST_SUBMITTED" -> wrap(
                    "AccessLoom — Access Request Submitted",
                    "Access request submitted",
                    "Request <strong>" + esc(vars.get("requestId")) + "</strong> for <strong>" + esc(vars.get("role")) + "</strong> in <strong>" + esc(vars.get("app")) + "</strong> (" + esc(vars.get("duration")) + " days) is now <strong>" + esc(vars.get("status")) + "</strong>.",
                    "View Request",
                    baseUrl + "/?tab=requests",
                    "You will be notified when an authorized reviewer records a decision."
            );
            case "ACCESS_REQUEST_DECISION" -> wrap(
                    "AccessLoom — Access Request " + esc(vars.get("decision")),
                    "Decision recorded: " + esc(vars.get("decision")),
                    "Request <strong>" + esc(vars.get("requestId")) + "</strong> for <strong>" + esc(vars.get("role")) + "</strong> has been marked <strong>" + esc(vars.get("decision")) + "</strong>.<br/>"
                            + "Note: " + esc(vars.getOrDefault("reason", "See AccessLoom for details.")),
                    "Open AccessLoom",
                    baseUrl + "/?tab=requests",
                    "All decisions are recorded in the immutable audit trail."
            );
            case "INCIDENT_RAISED" -> wrap(
                    "AccessLoom — Security Incident Raised (" + esc(vars.get("severity")) + ")",
                    "Security incident requires review",
                    "Incident <strong>" + esc(vars.get("title")) + "</strong> was raised with severity <strong>" + esc(vars.get("severity")) + "</strong>.",
                    "Open Incident Console",
                    baseUrl + "/?tab=incidents",
                    "AI analysis is advisory only; human reviewers control final triage and resolution."
            );
            case "ROLE_CHANGED" -> wrap(
                    "AccessLoom — Your Role Has Been Updated",
                    "Role update notification",
                    "Your AccessLoom role in <strong>" + esc(vars.get("workspace")) + "</strong> has been updated to <strong>" + esc(vars.get("newRole")) + "</strong>.",
                    "Open AccessLoom",
                    baseUrl,
                    "If you did not expect this change, contact your Security Team immediately."
            );
            case "ACCOUNT_SUSPENDED" -> wrap(
                    "AccessLoom — Account Suspended",
                    "Your account has been suspended",
                    "Your access to <strong>" + esc(vars.get("workspace")) + "</strong> has been suspended by an administrator.",
                    "Contact Support",
                    baseUrl,
                    "If you believe this is a mistake, reach out to your organization's IAM administrator."
            );
            default -> wrap(
                    "AccessLoom Notification",
                    esc(vars.getOrDefault("title", "Workspace Notification")),
                    esc(vars.getOrDefault("message", "You have a new update in AccessLoom.")),
                    "Open AccessLoom",
                    baseUrl,
                    "This is an automated message from AccessLoom."
            );
        };
    }

    private static RenderedEmail wrap(String subject, String heading, String bodyHtml,
                                      String ctaLabel, String ctaUrl, String footerNote) {
        String safeUrl = ctaUrl != null ? esc(ctaUrl) : "https://accessloom.vercel.app";
        String html = """
                <!doctype html>
                <html>
                <body style="margin:0;padding:24px;background:#f4f7f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#0f172a;">
                  <div style="max-width:560px;margin:0 auto;background:#ffffff;border:1px solid #d8dee6;border-radius:10px;overflow:hidden;">
                    <div style="background:#0f766e;color:#ffffff;padding:18px 24px;font-weight:600;font-size:16px;letter-spacing:-0.01em;">
                      AccessLoom · Identity &amp; Access Governance
                    </div>
                    <div style="padding:24px;">
                      <h2 style="margin:0 0 12px;font-size:18px;color:#0f172a;">%s</h2>
                      <p style="margin:0 0 20px;font-size:14px;line-height:1.55;color:#334155;">%s</p>
                      <a href="%s" style="display:inline-block;background:#0f766e;color:#ffffff;text-decoration:none;font-weight:600;font-size:13.5px;padding:10px 18px;border-radius:6px;">%s</a>
                      <p style="margin:22px 0 0;font-size:12px;line-height:1.5;color:#64748b;border-top:1px solid #e6ebf1;padding-top:14px;">%s</p>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(heading, bodyHtml, safeUrl, esc(ctaLabel), esc(footerNote));
        String plain = heading + "\n\n"
                + bodyHtml.replaceAll("<br\\s*/?>", "\n").replaceAll("<[^>]+>", "")
                + "\n\n" + ctaLabel + ": " + (ctaUrl != null ? ctaUrl : "")
                + "\n\n" + footerNote;
        return new RenderedEmail(subject, html, plain);
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
