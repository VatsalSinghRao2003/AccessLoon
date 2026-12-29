# Keeping Render Free Tier Awake

Render's Free web service tier automatically spins down after **15 minutes** without inbound external HTTP traffic. A running backend cannot prevent this from inside itself (Render ignores loopback/self-pings).

## What AccessLoom Already Does
1. **Zero-DB Ping Endpoint**: `GET /api/v1/health/ping` returns `200 OK` immediately without touching PostgreSQL.
2. **Active Browser Keep-Alive**: While any AccessLoom tab is open and visible, the frontend pings `/api/v1/health/ping` every 8 minutes.
3. **Cold-Start Auto-Retry**: API calls automatically retry once if the backend returns `502`/`503`/`504` or a transient network error while waking up.
4. **GitHub Actions Cron**: `.github/workflows/keep-alive.yml` runs every 5 minutes as a free backup (best-effort; GitHub may delay scheduled runs).

## Recommended 1-Minute Setup for 24/7 Awake (Free)
Because GitHub Actions cron can be delayed past 15 minutes, pair it with a free external uptime pinger:
1. Sign up at [cron-job.org](https://cron-job.org) or [UptimeRobot](https://uptimerobot.com) (free).
2. Create an HTTP `GET` job every **10 minutes** pointing to:
   ```
   https://accesspilot-w059.onrender.com/api/v1/health/ping
   ```
3. Save & enable. Your backend will stay warm 24/7 without hitting the database.
