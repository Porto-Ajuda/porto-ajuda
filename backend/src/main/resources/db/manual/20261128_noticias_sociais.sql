-- Curadoria de notícias sociais. Executar manualmente no Supabase aprovado, após backup.
-- A migração é aditiva, não modifica registros/tabelas existentes e nunca roda no startup.
BEGIN;

CREATE TABLE IF NOT EXISTS public.noticias_sociais (
    id BIGSERIAL PRIMARY KEY,
    canonical_url TEXT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    headline VARCHAR(500) NOT NULL,
    summary VARCHAR(300),
    source_name VARCHAR(120) NOT NULL,
    published_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    municipality VARCHAR(40) NOT NULL CHECK (municipality IN (
        'Santos', 'São Vicente', 'Praia Grande', 'Guarujá', 'Cubatão',
        'Bertioga', 'Mongaguá', 'Itanhaém', 'Peruíbe')),
    cause_id VARCHAR(40) NOT NULL CHECK (cause_id IN (
        'alimentacao', 'criancas-adolescentes', 'idosos', 'saude', 'educacao',
        'animais', 'meio-ambiente', 'moradia', 'pessoas-com-deficiencia', 'mulheres',
        'cultura-esporte', 'emergencias', 'assistencia-social', 'direitos-humanos-cidadania')),
    relevance_score SMALLINT NOT NULL CHECK (relevance_score BETWEEN 0 AND 100),
    classification_justification VARCHAR(800) NOT NULL,
    geographic_evidence VARCHAR(500) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED'
        CHECK (status IN ('PUBLISHED', 'HIDDEN', 'BLOCKED')),
    moderation_reason VARCHAR(2000),
    image_url TEXT,
    verified_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_noticias_sociais_canonical_url UNIQUE (canonical_url),
    CONSTRAINT uq_noticias_sociais_content_hash UNIQUE (content_hash),
    CONSTRAINT ck_noticias_sociais_https_url CHECK (canonical_url LIKE 'https://%'),
    CONSTRAINT ck_noticias_sociais_image_https CHECK (image_url IS NULL OR image_url LIKE 'https://%')
);

CREATE INDEX IF NOT EXISTS ix_noticias_sociais_feed
    ON public.noticias_sociais (published_at DESC, relevance_score DESC)
    WHERE status = 'PUBLISHED';

CREATE TABLE IF NOT EXISTS public.noticias_sociais_refresh_state (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    lease_token UUID,
    lease_expires_at TIMESTAMPTZ,
    last_attempt_at TIMESTAMPTZ,
    last_success_at TIMESTAMPTZ,
    last_error_code VARCHAR(64),
    last_attempt_status VARCHAR(16) NOT NULL DEFAULT 'IDLE'
        CHECK (last_attempt_status IN ('IDLE', 'RUNNING', 'SUCCEEDED', 'PARTIAL', 'FAILED')),
    last_discovered INTEGER NOT NULL DEFAULT 0 CHECK (last_discovered >= 0),
    last_accepted INTEGER NOT NULL DEFAULT 0 CHECK (last_accepted >= 0),
    last_provider_requests SMALLINT NOT NULL DEFAULT 0 CHECK (last_provider_requests BETWEEN 0 AND 4),
    last_feed_requests SMALLINT NOT NULL DEFAULT 0 CHECK (last_feed_requests BETWEEN 0 AND 40),
    last_duplicate_count INTEGER NOT NULL DEFAULT 0 CHECK (last_duplicate_count >= 0),
    last_rejection_counts JSONB NOT NULL DEFAULT '{}'::jsonb,
    manual_refresh_day DATE,
    manual_refresh_count SMALLINT NOT NULL DEFAULT 0 CHECK (manual_refresh_count >= 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.noticias_sociais_refresh_runs (
    run_id UUID PRIMARY KEY,
    trigger_type VARCHAR(16) NOT NULL CHECK (trigger_type IN ('MANUAL', 'SCHEDULED')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('RUNNING', 'SUCCEEDED', 'PARTIAL', 'FAILED')),
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    discovered INTEGER NOT NULL DEFAULT 0 CHECK (discovered >= 0),
    accepted INTEGER NOT NULL DEFAULT 0 CHECK (accepted >= 0),
    provider_requests SMALLINT NOT NULL DEFAULT 0 CHECK (provider_requests BETWEEN 0 AND 4),
    feed_requests SMALLINT NOT NULL DEFAULT 0 CHECK (feed_requests BETWEEN 0 AND 40),
    duplicate_count INTEGER NOT NULL DEFAULT 0 CHECK (duplicate_count >= 0),
    rejected_count INTEGER NOT NULL DEFAULT 0 CHECK (rejected_count >= 0),
    error_code VARCHAR(64),
    rejection_counts JSONB NOT NULL DEFAULT '{}'::jsonb
);
CREATE INDEX IF NOT EXISTS ix_noticias_sociais_refresh_runs_started
    ON public.noticias_sociais_refresh_runs (started_at DESC);

INSERT INTO public.noticias_sociais_refresh_state (id)
VALUES (1)
ON CONFLICT (id) DO NOTHING;

COMMIT;
