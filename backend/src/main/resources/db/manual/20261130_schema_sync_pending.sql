-- Manual-only consolidated synchronization for the observed Supabase development schema.
-- Run this file ONCE instead of running 20261128_noticias_sociais.sql and
-- 20261129_user_module_batch_01.sql separately. It also extracts only the
-- usuario_causas_preferidas table from 20261124_recommendation_cause_taxonomy.sql.
-- Do NOT run 20261124 unchanged: the live osc_causas constraints already match
-- the 20261125 compatibility migration, and its old preflight is stale.
-- This transaction creates missing structures only; it never updates/deletes
-- users, NGOs, sessions, preferences, or existing news.

BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '5min';

DO $preflight$
DECLARE
    v_session_owner NAME;
    v_controls_owner NAME;
BEGIN
    IF to_regclass('public.usuarios') IS NULL
       OR to_regclass('public.sessoes_usuario') IS NULL
       OR to_regclass('public.admin_auth_controls') IS NULL
       OR to_regclass('public.osc_causas') IS NULL THEN
        RAISE EXCEPTION 'Preflight: a required baseline table is missing; stop and review the migration history.';
    END IF;

    SELECT pg_get_userbyid(relowner)::name INTO v_session_owner
      FROM pg_class WHERE oid='public.sessoes_usuario'::regclass;
    SELECT pg_get_userbyid(relowner)::name INTO v_controls_owner
      FROM pg_class WHERE oid='public.admin_auth_controls'::regclass;
    IF current_user <> v_session_owner OR current_user <> v_controls_owner
       OR current_user IN ('anon','authenticated','public')
       OR NOT has_schema_privilege(current_user,'public','CREATE')
       OR NOT has_table_privilege(current_user,'public.usuarios','REFERENCES')
       OR NOT has_table_privilege(current_user,'public.sessoes_usuario','REFERENCES') THEN
        RAISE EXCEPTION 'Preflight: run as the verified JDBC schema owner of sessoes_usuario/admin_auth_controls; required privileges are absent.';
    END IF;

    -- 20261125's expanded cause checks are already installed in this database.
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
         WHERE conrelid='public.osc_causas'::regclass AND conname='ck_osc_causas_causa'
           AND contype='c' AND convalidated
           AND pg_get_constraintdef(oid) LIKE '%DIREITOS_HUMANOS_CIDADANIA%'
    ) OR NOT EXISTS (
        SELECT 1 FROM pg_constraint
         WHERE conrelid='public.osc_causas'::regclass AND conname='ck_osc_causas_principal'
           AND contype='c' AND convalidated
           AND pg_get_constraintdef(oid) LIKE '%DIREITOS_HUMANOS_CIDADANIA%'
    ) THEN
        RAISE EXCEPTION 'Preflight: expected expanded OSC cause constraints are absent or different.';
    END IF;

    IF to_regclass('public.usuario_causas_preferidas') IS NOT NULL
       OR to_regclass('public.noticias_sociais') IS NOT NULL
       OR to_regclass('public.noticias_sociais_refresh_state') IS NOT NULL
       OR to_regclass('public.noticias_sociais_refresh_runs') IS NOT NULL
       OR to_regclass('public.usuario_aceites') IS NOT NULL
       OR to_regclass('public.sessoes_usuario_refresh_consumidos') IS NOT NULL THEN
        RAISE EXCEPTION 'Preflight: a target relation already exists; do not recreate it. Run verification and reconcile manually.';
    END IF;
END
$preflight$;

-- Cause preferences: extracted from 20261124 without its stale cause CHECK DDL.
CREATE TABLE public.usuario_causas_preferidas (
    id_usuario INTEGER NOT NULL,
    tipo_ong VARCHAR(40) NOT NULL,
    CONSTRAINT pk_usuario_causas_preferidas PRIMARY KEY (id_usuario, tipo_ong),
    CONSTRAINT fk_usuario_causas_preferidas_usuario
        FOREIGN KEY (id_usuario) REFERENCES public.usuarios(id) ON DELETE CASCADE,
    CONSTRAINT ck_usuario_causas_preferidas_tipo CHECK (
        tipo_ong IN (
            'alimentacao','criancas-adolescentes','idosos','saude','educacao',
            'animais','meio-ambiente','moradia','pessoas-com-deficiencia',
            'mulheres','cultura-esporte','emergencias','assistencia-social',
            'direitos-humanos-cidadania'
        )
    )
);

-- Social news, refresh lease and run history from 20261128_noticias_sociais.sql.
CREATE TABLE public.noticias_sociais (
    id BIGSERIAL PRIMARY KEY,
    canonical_url TEXT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    headline VARCHAR(500) NOT NULL,
    summary VARCHAR(300),
    source_name VARCHAR(120) NOT NULL,
    published_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    municipality VARCHAR(40) NOT NULL CHECK (municipality IN (
        'Santos','São Vicente','Praia Grande','Guarujá','Cubatão',
        'Bertioga','Mongaguá','Itanhaém','Peruíbe')),
    cause_id VARCHAR(40) NOT NULL CHECK (cause_id IN (
        'alimentacao','criancas-adolescentes','idosos','saude','educacao',
        'animais','meio-ambiente','moradia','pessoas-com-deficiencia','mulheres',
        'cultura-esporte','emergencias','assistencia-social','direitos-humanos-cidadania')),
    relevance_score SMALLINT NOT NULL CHECK (relevance_score BETWEEN 0 AND 100),
    classification_justification VARCHAR(800) NOT NULL,
    geographic_evidence VARCHAR(500) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED'
        CHECK (status IN ('PUBLISHED','HIDDEN','BLOCKED')),
    moderation_reason VARCHAR(2000),
    image_url TEXT,
    verified_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_noticias_sociais_canonical_url UNIQUE (canonical_url),
    CONSTRAINT uq_noticias_sociais_content_hash UNIQUE (content_hash),
    CONSTRAINT ck_noticias_sociais_https_url CHECK (canonical_url LIKE 'https://%'),
    CONSTRAINT ck_noticias_sociais_image_https
        CHECK (image_url IS NULL OR image_url LIKE 'https://%')
);
CREATE INDEX ix_noticias_sociais_feed
    ON public.noticias_sociais (published_at DESC, relevance_score DESC)
    WHERE status='PUBLISHED';

CREATE TABLE public.noticias_sociais_refresh_state (
    id SMALLINT PRIMARY KEY CHECK (id=1),
    lease_token UUID,
    lease_expires_at TIMESTAMPTZ,
    last_attempt_at TIMESTAMPTZ,
    last_success_at TIMESTAMPTZ,
    last_error_code VARCHAR(64),
    last_attempt_status VARCHAR(16) NOT NULL DEFAULT 'IDLE'
        CHECK (last_attempt_status IN ('IDLE','RUNNING','SUCCEEDED','PARTIAL','FAILED')),
    last_discovered INTEGER NOT NULL DEFAULT 0 CHECK (last_discovered>=0),
    last_accepted INTEGER NOT NULL DEFAULT 0 CHECK (last_accepted>=0),
    last_provider_requests SMALLINT NOT NULL DEFAULT 0 CHECK (last_provider_requests BETWEEN 0 AND 4),
    last_feed_requests SMALLINT NOT NULL DEFAULT 0 CHECK (last_feed_requests BETWEEN 0 AND 40),
    last_duplicate_count INTEGER NOT NULL DEFAULT 0 CHECK (last_duplicate_count>=0),
    last_rejection_counts JSONB NOT NULL DEFAULT '{}'::jsonb,
    manual_refresh_day DATE,
    manual_refresh_count SMALLINT NOT NULL DEFAULT 0 CHECK (manual_refresh_count>=0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE public.noticias_sociais_refresh_runs (
    run_id UUID PRIMARY KEY,
    trigger_type VARCHAR(16) NOT NULL CHECK (trigger_type IN ('MANUAL','SCHEDULED')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('RUNNING','SUCCEEDED','PARTIAL','FAILED')),
    started_at TIMESTAMPTZ NOT NULL,
    finished_at TIMESTAMPTZ,
    discovered INTEGER NOT NULL DEFAULT 0 CHECK (discovered>=0),
    accepted INTEGER NOT NULL DEFAULT 0 CHECK (accepted>=0),
    provider_requests SMALLINT NOT NULL DEFAULT 0 CHECK (provider_requests BETWEEN 0 AND 4),
    feed_requests SMALLINT NOT NULL DEFAULT 0 CHECK (feed_requests BETWEEN 0 AND 40),
    duplicate_count INTEGER NOT NULL DEFAULT 0 CHECK (duplicate_count>=0),
    rejected_count INTEGER NOT NULL DEFAULT 0 CHECK (rejected_count>=0),
    error_code VARCHAR(64),
    rejection_counts JSONB NOT NULL DEFAULT '{}'::jsonb
);
CREATE INDEX ix_noticias_sociais_refresh_runs_started
    ON public.noticias_sociais_refresh_runs (started_at DESC);

-- One operational singleton row, not an existing user/NGO record.
INSERT INTO public.noticias_sociais_refresh_state (id) VALUES (1);

-- New registrations only. No historical acceptance rows are fabricated.
CREATE TABLE public.usuario_aceites (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    usuario_id INTEGER REFERENCES public.usuarios(id) ON DELETE SET NULL,
    tipo_documento VARCHAR(32) NOT NULL
        CHECK (tipo_documento IN ('TERMOS_USO','POLITICA_PRIVACIDADE')),
    versao_documento VARCHAR(64) NOT NULL,
    aceito_em TIMESTAMPTZ NOT NULL,
    origem VARCHAR(40) NOT NULL,
    CONSTRAINT ck_usuario_aceites_document_version CHECK (length(trim(versao_documento))>0),
    CONSTRAINT ck_usuario_aceites_origin CHECK (length(trim(origem))>0)
);
CREATE INDEX idx_usuario_aceites_usuario_data
    ON public.usuario_aceites (usuario_id, aceito_em DESC);

-- Hashes only; plaintext refresh tokens are never stored.
CREATE TABLE public.sessoes_usuario_refresh_consumidos (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    sessao_id BIGINT NOT NULL REFERENCES public.sessoes_usuario(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    consumido_em TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_refresh_consumidos_sessao
    ON public.sessoes_usuario_refresh_consumidos (sessao_id, consumido_em);

COMMENT ON TABLE public.usuario_causas_preferidas IS
    'Causas salvas explicitamente pelo titular; não representa comportamento de navegação.';
COMMENT ON TABLE public.usuario_aceites IS
    'Eventos de aceite com versão e horário do servidor; vínculo anonimizado na exclusão definitiva.';
COMMENT ON TABLE public.sessoes_usuario_refresh_consumidos IS
    'Hashes de refresh tokens consumidos, vinculados à sessão para detectar replay.';
COMMENT ON TABLE public.noticias_sociais_refresh_state IS
    'Estado singleton do worker, com lease distribuído, contadores e último resultado.';

-- The Spring application serves public news through its JSON/RSS endpoints;
-- direct Supabase REST access to these tables is not required. Protect all six
-- new relations from anon/authenticated and permit only the verified JDBC role.
DO $backend_acl$
DECLARE
    v_backend_role NAME := current_user;
    v_backend_oid OID;
    v_table_name TEXT;
    v_table_oid OID;
    v_grantee RECORD;
BEGIN
    SELECT oid INTO v_backend_oid FROM pg_roles WHERE rolname=v_backend_role;
    FOREACH v_table_name IN ARRAY ARRAY[
        'usuario_causas_preferidas','noticias_sociais',
        'noticias_sociais_refresh_state','noticias_sociais_refresh_runs',
        'usuario_aceites','sessoes_usuario_refresh_consumidos'
    ] LOOP
        SELECT c.oid INTO v_table_oid
          FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
         WHERE n.nspname='public' AND c.relname=v_table_name;
        EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY',v_table_name);
        EXECUTE format('REVOKE ALL PRIVILEGES ON TABLE public.%I FROM PUBLIC',v_table_name);
        FOR v_grantee IN
            SELECT DISTINCT r.rolname
              FROM pg_class c
              CROSS JOIN LATERAL aclexplode(COALESCE(c.relacl,acldefault('r',c.relowner))) acl
              JOIN pg_roles r ON r.oid=acl.grantee
             WHERE c.oid=v_table_oid AND acl.grantee NOT IN (c.relowner,v_backend_oid,0)
        LOOP
            EXECUTE format('REVOKE ALL PRIVILEGES ON TABLE public.%I FROM %I',
                           v_table_name,v_grantee.rolname);
        END LOOP;
        EXECUTE format('CREATE POLICY %I ON public.%I FOR ALL TO %I USING (true) WITH CHECK (true)',
                       'pa_backend_'||v_table_name,v_table_name,v_backend_role);
        EXECUTE format('GRANT SELECT,INSERT,UPDATE,DELETE ON TABLE public.%I TO %I',
                       v_table_name,v_backend_role);
    END LOOP;
END
$backend_acl$;

DO $postflight$
BEGIN
    IF (SELECT count(*) FROM information_schema.tables
         WHERE table_schema='public' AND table_type='BASE TABLE'
           AND table_name IN ('usuario_causas_preferidas','noticias_sociais',
             'noticias_sociais_refresh_state','noticias_sociais_refresh_runs',
             'usuario_aceites','sessoes_usuario_refresh_consumidos')) <> 6 THEN
        RAISE EXCEPTION 'Postflight: uma ou mais tabelas consolidadas estão ausentes.';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM public.noticias_sociais_refresh_state WHERE id=1) THEN
        RAISE EXCEPTION 'Postflight: estado singleton do worker não foi criado.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
         WHERE n.nspname='public' AND c.relname IN ('usuario_causas_preferidas',
           'noticias_sociais','noticias_sociais_refresh_state','noticias_sociais_refresh_runs',
           'usuario_aceites','sessoes_usuario_refresh_consumidos')
           AND NOT c.relrowsecurity
    ) THEN
        RAISE EXCEPTION 'Postflight: RLS desabilitada em uma relação nova.';
    END IF;
END
$postflight$;

COMMIT;
