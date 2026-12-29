# AccessLoom Security Audit & Production Readiness Checklist

## Findings Remediated (Implemented & Verified)

| Severity | Area | Finding | Remediation | Affected File |
|---|---|---|---|---|
| **HIGH** | JWT Auth | Missing `iss` / `aud` claims and validation on JWTs | Added `issuer("accessloom")`, `audience("accessloom-api")`, `jti` claims and enforced `requireIssuer` / `requireAudience` during `parseToken()` | `identity/JwtService.java` |
| **HIGH** | Auth | Deactivated users (`active=false`) could authenticate; invalid password returned `400` instead of `401` | Checked `user.isActive()` and threw `BadCredentialsException` mapped to `401 Unauthorized` | `identity/AuthController.java`, `common/GlobalExceptionHandler.java` |
| **MEDIUM** | Upload Security | Raw uploaded filename not sanitized; no PDF magic-bytes check or max page limit | Added `sanitizeFileName()`, `%PDF-` header check, and `MAX_PDF_PAGES = 100` cap | `ingestion/PolicyIngestionService.java` |
| **MEDIUM** | DoS / Rate Limit | In-memory rate-limiter bucket map could grow unbounded under spoofed `X-Forwarded-For` | Added expired-entry eviction sweep when tracked keys exceed `5,000` | `common/RateLimitFilter.java` |
| **MEDIUM** | Error Handling | No fallback exception handler for unexpected 500 errors | Added generic `Exception` handler returning safe RFC 7807 `ProblemDetail` without stack trace/SQL exposure | `common/GlobalExceptionHandler.java` |
| **MEDIUM** | Security Headers | Missing HSTS and CSP response headers | Added `httpStrictTransportSecurity` and `contentSecurityPolicy("default-src 'self'; frame-ancestors 'none'")` | `identity/SecurityConfig.java` |
| **MEDIUM** | DevOps / CI | No automated build/test CI workflow | Added `.github/workflows/ci.yml` running `mvn test` and `npm run build` | `.github/workflows/ci.yml` |
| **LOW** | Container Liveness | Dockerfile healthcheck hit DB-backed `/actuator/health` | Switched liveness probe to zero-DB `/api/v1/health/ping` | `backend/Dockerfile` |

## Remaining Risks & External Requirements
- **PostgreSQL + pgvector verification**: H2 tests pass locally, but PostgreSQL-specific queries/migrations should be verified in a staging PostgreSQL 17 instance with `pgvector`.
- **Distributed rate limiting**: `RateLimitFilter` uses an in-memory map per instance. For multi-replica horizontal scaling, enforce rate limits at an API gateway (Cloudflare / Nginx / Envoy) or Redis.
- **24/7 Render Free tier keep-alive**: GitHub Actions cron can be delayed past Render's 15-minute idle sleep. Pair with an external pinger (`cron-job.org` or UptimeRobot) targeting `/api/v1/health/ping` every 10 minutes (see `docs/RENDER_KEEP_ALIVE.md`).
- **Database migrations**: Production currently relies on `HIBERNATE_DDL_AUTO=update`; adopt versioned Flyway/Liquibase migrations before large multi-region rollouts.
- **LLM API keys & TLS**: Production deployment requires setting strong `ACCESSPILOT_JWT_SECRET`, restricting `ACCESSPILOT_CORS_ORIGINS`, enabling HTTPS termination, and configuring secret rotation outside git.

## Deployment Readiness Checklist
- [x] Non-root container user (`USER app` in `backend/Dockerfile`)
- [x] Graceful shutdown (`server.shutdown: graceful`)
- [x] Zero-DB liveness ping (`/api/v1/health/ping`)
- [x] Strict JWT `iss`/`aud`/`exp` validation & production default-secret rejection
- [x] Server-side RBAC & self-approval block
- [x] Read-only advisory AI agents (zero provisioning tools)
- [x] Automated CI workflow (`mvn test` + `npm run build`)
- [ ] External staging PostgreSQL + Flyway migration dry-run
- [ ] External uptime monitor (for Render Free tier)
- [ ] Organization-level secret manager & backup restore drill
