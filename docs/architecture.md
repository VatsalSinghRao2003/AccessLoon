# AccessPilot — Architecture Overview

## Why AccessPilot Stands Out vs. Traditional ITSM
Traditional ITSM tools treat access requests as plain text tickets routed blindly to managers. **AccessPilot** is a **multi-tenant, plug-and-play AI Access Governance & Policy Copilot**:
1. **Company-in-a-Box Onboarding**: Any company can create an isolated workspace, upload their own policy PDFs/Markdown/TXT knowledge base, import or configure applications, roles, permissions, and SoD conflict rules (or start from a template), and immediately run AI-assisted governance tailored to their own policies.
2. **Dual-Engine Evaluation (Deterministic + Agentic)**:
   - **Deterministic Java Risk & SoD Graph Engine**: Evaluates role eligibility, privilege sensitivity, excessive duration, active grant conflicts, and computes the **blast-radius** of granting the requested role.
   - **Controlled Read-Only Policy Agent (Spring AI)**: Executes a multi-step investigation (employee profile lookup -> current grants -> SoD conflict check -> tenant-scoped hybrid KB search -> evidence synthesis) and produces a structured advisory brief with verbatim policy citations.
3. **Defense-in-Depth Guardrails**:
   - Prompt-injection detector & delimiter hardening for uploaded docs and request justifications.
   - PII/secret redactor before prompts and logs.
   - Server-side citation verifier (rejects any chunk ID not retrieved from an `ACTIVE` policy in the caller's tenant).
   - Strict schema validation + safe `NEEDS_HUMAN_REVIEW` fallback when AI is unavailable or ungrounded.
   - Built-in **AI Evaluation & Guardrail Scorecard** (runs real synthetic benchmark cases: valid evidence, missing evidence, SoD conflict, prompt injection).

## System Architecture

```mermaid
flowchart LR
    UI["React + TypeScript + Vite"] --> API["Spring Boot API (JWT + RBAC + Tenant Filter)"]
    API --> Core["Modular Monolith Core"]
    Core --> DB[("PostgreSQL + pgvector\n(or H2 in local dev)")]
    Core --> Risk["Deterministic Risk & SoD Graph Engine"]
    Core --> Agent["Spring AI Policy Agent\n(Read-Only Tools)"]
    Agent --> Guard["Guardrails Pipeline\n(Injection + PII + Citation Verifier)"]
    Guard --> KB["Tenant Knowledge Base\n(Hybrid Vector + Keyword Search)"]
    KB --> DB
    Agent --> LLM["LLM Provider\n(Ollama / OpenAI / Local Fallback)"]
```

## Module Boundaries (`com.accesspilot`)
- `common`: Config, error handling (`ProblemDetail`), correlation IDs, DTO helpers, base entities.
- `identity`: Users, BCrypt hashing, JWT auth, RBAC (`EMPLOYEE`, `MANAGER`, `SECURITY_REVIEWER`, `POLICY_ADMIN`, `AUDITOR`).
- `tenant`: Company workspaces, plug-and-play onboarding wizard, CSV/JSON starter imports.
- `catalog`: Applications, roles, permissions, sensitivity levels, active employee grants.
- `request`: Access request lifecycle, state machine, validation, duplicate detection.
- `policy`: Policy documents, versions (`DRAFT`, `PROCESSING`, `ACTIVE`, `SUPERSEDED`, `ARCHIVED`, `FAILED`), metadata.
- `ingestion`: Secure PDF/TXT/MD upload validation, text extraction, page-aware chunking, embedding generation.
- `retrieval`: Tenant-scoped hybrid vector + lexical search over active policy chunks.
- `risk`: Deterministic rules engine, SoD conflict graph, blast-radius computation, risk bands.
- `copilot`: Controlled read-only Spring AI agent, prompt-injection & PII guardrails, structured output, citation verifier, AI evaluation runner.
- `approval`: Manager/Security tasks, self-approval block, optimistic locking, decision history.
- `audit`: Append-only event log with actor, action, correlation ID, and JSON evidence snapshot.
- `analytics`: Dashboard KPIs, risk distribution, policy coverage, ingestion health.
