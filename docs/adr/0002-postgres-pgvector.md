# ADR 0002: PostgreSQL + pgvector with Local H2 Dev Profile

## Status
Accepted

## Context
A single source of truth keeps transactional access requests, audit events, and policy chunk embeddings consistent. However, developers may not have Docker installed locally during initial setup.

## Decision
Target **PostgreSQL 17 + pgvector** in production (`prod`/`postgres` profile and `docker-compose.yml`). Provide a zero-dependency **H2 (PostgreSQL compatibility mode)** + pluggable hybrid vector/BM25 retrieval store in the default `dev` profile so anyone can run, test, and demo the entire platform immediately.
