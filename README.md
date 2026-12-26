# AccessLoom — Multi-Tenant AI Access Governance & Policy Copilot

**AccessLoom** *(formerly AccessPilot)* weaves company policies, roles, Segregation-of-Duties (SoD) conflict graphs, and read-only AI agents into one plug-and-play enterprise access governance platform. Any company can spin up an isolated workspace, upload their own policy Knowledge Base (PDF/TXT/MD), configure apps, roles, and Segregation-of-Duties (SoD) conflict rules, and evaluate employee access requests using a **dual deterministic + controlled agentic AI engine** with defense-in-depth guardrails.

> **Educational Portfolio Project:** Uses synthetic company data (`Northstar Systems`). Does not connect to real IAM providers or auto-provision privileged access.

## What Makes AccessPilot Stand Out
- **Company-in-a-Box Multi-Tenant Onboarding:** Create an isolated workspace for *any* company using starter templates (`Fintech Enterprise`, `Healthcare / HIPAA`, `SaaS Startup`, or `Blank Custom`) and upload your own policies.
- **Knowledge Base & Hybrid Retrieval:** Upload `PDF`, `TXT`, or `MD` policies (or paste policy text directly). Documents are SHA-256 checksummed, scanned for prompt injection, chunked with page/section tracking, embedded, and queried via **hybrid cosine vector + keyword overlap search** scoped strictly to the caller's tenant and `ACTIVE` policies.
- **Dual-Engine Evaluation:**
  - **Deterministic Risk & SoD Graph Engine:** Evaluates sensitivity, duration limits, department eligibility, duplicate grants, and Segregation-of-Duties conflicts (`ERP_VENDOR_CREATE` ↔ `ERP_PAYMENT_APPROVE`). Renders an interactive **Entitlement-Risk & SoD Blast-Radius Graph**.
  - **Controlled Read-Only Policy Agent:** Executes an auditable multi-step trace (`PiiRedactor` → `PromptInjectionGuard` → `readEmployeeProfile` → `searchTenantPolicyKB` → `evaluateDeterministicRiskGraph` → `CitationValidator` → `PolicyAgent`).
- **Defense-in-Depth Guardrails:**
  - Prompt-injection detection & neutralization on both user justifications and uploaded policy chunks.
  - PII & secret redaction (emails, phone numbers, API keys, bearer tokens, PAN/SSN-like patterns).
  - Server-side citation verification against retrieved `ACTIVE` tenant chunks.
  - Mandatory human approval with strict self-approval blocking.
- **Live AI Eval & Guardrail Scorecard:** Run a real benchmark suite against the active workspace's KB to measure prompt-injection blocking, PII redaction, benign non-flagging, retrieval grounding, and out-of-domain refusal.

## Tech Stack
- **Backend:** Java 21 LTS, Spring Boot `4.2.1`, Spring AI `2.1.0`, Spring Security + JWT, Spring Data JPA, Apache PDFBox `3.0.4`
- **Database:** H2 (PostgreSQL compatibility mode for zero-setup local dev) / **PostgreSQL 17 + pgvector** (`docker-compose.yml` + `db/postgres/V1__init_pgvector.sql`)
- **Frontend:** React 18, TypeScript, Vite 6, Lucide Icons

## Quick Start (Zero Cost, No Docker Required)

### 1. Run the Backend
```bash
cd backend
mvn spring-boot:run
```
API starts on `http://localhost:8080` and automatically seeds the **Northstar Systems** demo workspace.

### 2. Run the Frontend
```bash
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173`.

### Demo Accounts (Workspace: `northstar`, Password: `demo1234`)
| Email | Role | Best Demo Action |
|---|---|---|
| `alex.employee@example.test` | `EMPLOYEE` | Submit requests, inspect blast radius |
| `morgan.manager@example.test` | `MANAGER` | Approve low-risk departmental requests |
| `sam.security@example.test` | `SECURITY_REVIEWER` | Review SoD conflict & prompt-injection alerts |
| `taylor.admin@example.test` | `POLICY_ADMIN` | Upload PDFs/MD policies, add apps/roles/SoD rules |
| `audit.viewer@example.test` | `AUDITOR` | Inspect immutable audit trail & eval scorecard |

## Switching to PostgreSQL + pgvector + Ollama (Production Mode)
```bash
docker compose up -d
# Optional local LLM:
docker compose --profile ai up -d ollama
```
Set environment variables from `.env.example` with `SPRING_PROFILES_ACTIVE=postgres`.

## Running Tests & Builds
```bash
cd backend && mvn test
cd frontend && npm run build
```

## Architecture & ADRs
See [docs/architecture.md](docs/architecture.md), [AGENTS.md](AGENTS.md), and [docs/adr/](docs/adr/).
