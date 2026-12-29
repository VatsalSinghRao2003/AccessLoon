# AccessLoom Cloud Deployment Guide (Vercel + Render + Neon + Resend)

## 1. Neon PostgreSQL + pgvector
1. Create a Neon project and enable the `pgvector` extension (`CREATE EXTENSION IF NOT EXISTS vector;`).
2. Copy the JDBC connection string from Neon:
   ```
   jdbc:postgresql://<endpoint-host>/<dbname>?sslmode=require
   ```
3. Keep separate development and production branches.

## 2. Render Backend (`render.yaml`)
- Service type: Docker web service (`rootDir: backend`, `dockerfilePath: ./Dockerfile`).
- Health check path: `/api/v1/health/ping` (zero-DB liveness probe).
- Required secrets in Render Dashboard:
  - `SPRING_PROFILES_ACTIVE=postgres`
  - `DATABASE_URL` (Neon JDBC URL)
  - `DB_USERNAME` / `DB_PASSWORD`
  - `ACCESSPILOT_JWT_SECRET` (auto-generated strong 256-bit secret; default dev secret is rejected in prod)
  - `ACCESSPILOT_CORS_ORIGINS=https://accessloom.vercel.app`
  - `APP_PUBLIC_URL=https://accessloom.vercel.app`
- **One-time Platform Owner Bootstrap** (no hardcoded production admin password, no demo accounts seeded in `postgres`/`prod`):
  - Set `PLATFORM_OWNER_EMAIL` and `PLATFORM_OWNER_PASSWORD` (min 12 chars) for initial startup.
  - Once created and verified, remove `PLATFORM_OWNER_PASSWORD` from Render env vars.
- **Keep-alive on Render Free tier**: See [RENDER_KEEP_ALIVE.md](./RENDER_KEEP_ALIVE.md) to add a free 10-minute external ping to `/api/v1/health/ping`.

## 3. Vercel Frontend (`frontend/vercel.json`)
- Root directory: `frontend`
- Build command: `npm run build`
- Output directory: `dist`
- Public env var: `VITE_API_BASE_URL=https://<your-render-service>.onrender.com`
- Never store API secrets in `VITE_*` variables.

## 4. Resend Transactional Email (Optional Live Delivery)
- Free tier provides 3,000 emails/month (100/day) — verify current limits on resend.com.
- Verify your sending domain (SPF/DKIM DNS records) in Resend.
- Set in Render:
  - `EMAIL_ENABLED=true`
  - `RESEND_API_KEY=<secret>`
  - `EMAIL_FROM=AccessLoom <noreply@yourdomain.com>`
  - `EMAIL_REPLY_TO=support@yourdomain.com`
- When `EMAIL_ENABLED=false` or `RESEND_API_KEY` is blank, AccessLoom safely uses local preview logging and NEVER crashes or exposes raw tokens.
