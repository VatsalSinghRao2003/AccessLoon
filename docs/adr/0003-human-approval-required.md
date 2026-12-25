# ADR 0003: Advisory AI and Mandatory Human Approval

## Status
Accepted

## Context
LLMs can hallucinate, be manipulated via prompt injection in uploaded documents or user justifications, or lack context about unstated business rules.

## Decision
1. All AI tools exposed to the Policy Agent are **read-only**.
2. Deterministic Java rules and the SoD conflict graph control risk bands and routing.
3. Every privileged or conflicting access grant requires explicit human approval (`MANAGER` / `SECURITY_REVIEWER`).
4. Server-side citation validation enforces that every cited chunk ID came from the current tenant's retrieved `ACTIVE` policy chunks.
