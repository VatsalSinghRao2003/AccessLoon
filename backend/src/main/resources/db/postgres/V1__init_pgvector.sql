-- Reference PostgreSQL 17 + pgvector schema for production profile (SPRING_PROFILES_ACTIVE=postgres)
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS tenants (
    id UUID PRIMARY KEY,
    slug VARCHAR(80) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    industry VARCHAR(80),
    template_code VARCHAR(60),
    onboarding_complete BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS policy_chunks (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    policy_document_id UUID NOT NULL,
    chunk_index INT NOT NULL,
    page_number INT NOT NULL,
    section_path VARCHAR(255),
    content TEXT NOT NULL,
    embedding_json TEXT,
    embedding vector(128),
    injection_flagged BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_policy_chunks_tenant ON policy_chunks(tenant_id);
