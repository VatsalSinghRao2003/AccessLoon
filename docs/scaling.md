# AccessPilot Scalability & Production Architecture

Simple by default, built to scale **both vertically and horizontally** without unnecessary complexity.

## Vertical Scale (Single Node Efficiency)
- **Pre-parsed Vector & Token Cache (`HybridRetrievalService`):** Keeps `double[]` embeddings and token sets parsed once per tenant in a `ConcurrentHashMap`. Automatically evicted when policies are ingested or archived.
- **Composite DB Indexes:** All high-read tables (`access_requests`, `policy_documents`, `policy_chunks`, `audit_events`, `employee_grants`) carry composite indexes leading with `tenant_id`.
- **Bounded Thread Pool (`AsyncConfig`):** Core `4`, max `12`, queue `200` to prevent OOM under bursts.
- **HikariCP & Batch Inserts:** Configured pool bounds (`DB_POOL_MIN`/`DB_POOL_MAX`) + Hibernate JDBC batching (`batch_size: 50`).
- **GZIP Compression & Container JVM Tuning:** `server.compression.enabled=true` and `-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -XX:+UseG1GC` in `backend/Dockerfile`.

## Horizontal Scale (Multi-Instance / Cloud)
- **Stateless JWT Auth:** Zero server-side HTTP sessions; any backend replica can serve any request.
- **Graceful Shutdown & K8s Probes:** `server.shutdown=graceful` with `/actuator/health/liveness` and `/actuator/health/readiness`.
- **Paginated APIs (Safe Max Caps):** `GET /api/v1/access-requests/paged` (max `100`/page) and `GET /api/v1/audit-events/paged` (max `200`/page).
- **Rate Limiting (`RateLimitFilter`):** Per-IP fixed-window protection (`30/min` on auth/onboarding, `180/min` on API) returning HTTP `429` + `Retry-After`. For multi-pod clusters, move limits to API Gateway or Redis.
- **Compliance Exports:** `GET /api/v1/audit-events/export.csv` and `GET /api/v1/access-requests/export.csv` with spreadsheet formula-injection neutralization.
- **Postgres + pgvector Ready:** Switch `SPRING_PROFILES_ACTIVE=postgres` and deploy `backend/Dockerfile` + `frontend/Dockerfile` behind any load balancer.
