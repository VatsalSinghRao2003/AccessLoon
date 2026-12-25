# AccessPilot Production Deployment & Security Checklist

## Security Audit Status (Verified in Code)
- **Stateless JWT Auth (`JwtService`):** HMAC-SHA256 signed tokens; **fails fast on startup** in `prod`/`postgres` if `ACCESSPILOT_JWT_SECRET` is missing, `< 32` chars, or matches the default dev key.
- **Role-Based Access Control (`@PreAuthorize`):**
  - `POLICY_ADMIN`, `SECURITY_REVIEWER`: manage policies, SoD rules, catalog, AI agents, and full traces.
  - `AUDITOR`: read-only access to audit trail, CSV exports, and AI evaluation suite.
  - `MANAGER`: approve/reject low/medium-risk requests.
  - `EMPLOYEE`: own requests only; internal `trace` array stripped server-side.
- **Self-Approval Block:** Server-side `AccessDeniedException` if approver is requester or target.
- **Multi-Tenant Isolation:** `tenantId` is always derived from authenticated JWT principal, never trusted from request body/query params.
- **HTTP Security Headers (`SecurityConfig`):** `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`.
- **Rate Limiting (`RateLimitFilter`):** `30/min` on login/onboarding, `180/min` on API (`429` + `Retry-After: 60`).
- **Upload & Export Safety:** PDF/TXT/MD extension allowlist, 10 MB cap, SHA-256 checksum, prompt-injection scan, and CSV formula-injection neutralization.
- **Multi-Agent Safety:** All 4 agents (`GuardrailAgent`, `KnowledgeBaseAgent`, `RiskGraphAgent`, `ComplianceReviewAgent`) are strictly **read-only advisory**. Zero grant/revoke tools exist.

## Production Deploy Steps (Render + Neon Postgres + Vercel)
1. **Database (Neon Free):** Create a PostgreSQL 17 database with `pgvector` enabled. Run [V1__init_pgvector.sql](file:///Users/vatsalsinghrao/Desktop/AccessPilot/backend/src/main/resources/db/postgres/V1__init_pgvector.sql).
2. **Backend (Render via `render.yaml`):** Connect repo, set `DATABASE_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `ACCESSPILOT_CORS_ORIGINS=https://your-frontend.vercel.app`. `ACCESSPILOT_JWT_SECRET` is auto-generated.
3. **Frontend (Vercel):** Set root directory to `frontend/`, build command `npm run build`, output directory `dist`. Configure API proxy rewrite from `/api/*` to your Render backend URL.
4. **Before Sharing Publicly:**
   - Use synthetic data only.
   - Change or disable demo seed accounts (`SeedDataInitializer`) if hosting for real external users.
   - Add HTTPS at the ingress/CDN (default on Vercel & Render).
