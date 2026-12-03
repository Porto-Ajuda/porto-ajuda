-- Expands geography and adds chronological public-history indexes. Manual execution only.
-- Run after 20261130_social_news_reference_only.sql and its read-only preflight.
-- Existing geographic values remain NULL; legacy records are not backfilled.
-- RLS, grants, ownership, unrelated constraints, and existing ranking indexes are untouched.
BEGIN;

DO $$
DECLARE
    actual_type TEXT;
    old_municipality_def TEXT;
    other_check_name TEXT;
    old_scope_def TEXT;
    index_def TEXT;
    index_oid REGCLASS;
BEGIN
    IF to_regclass('public.noticias_sociais') IS NULL THEN
        RAISE EXCEPTION 'Required table public.noticias_sociais is missing; run the base migration first';
    END IF;

    SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
      FROM pg_attribute a
     WHERE a.attrelid = 'public.noticias_sociais'::regclass
       AND a.attname = 'municipality' AND NOT a.attisdropped;
    IF actual_type IS DISTINCT FROM 'character varying(40)' THEN
        RAISE EXCEPTION 'Unexpected municipality type: %', actual_type;
    END IF;

    -- This is the exact automatically named inline allowlist constraint from the base migration.
    SELECT pg_get_constraintdef(oid, true) INTO old_municipality_def
      FROM pg_constraint
     WHERE conrelid = 'public.noticias_sociais'::regclass
       AND conname = 'noticias_sociais_municipality_check' AND contype = 'c';
    IF old_municipality_def IS NOT NULL THEN
        IF old_municipality_def NOT ILIKE '%municipality%'
           OR old_municipality_def ILIKE '%geographic_scope%'
           OR old_municipality_def NOT ILIKE '%Santos%'
           OR old_municipality_def NOT ILIKE '%São Vicente%'
           OR old_municipality_def NOT ILIKE '%Praia Grande%'
           OR old_municipality_def NOT ILIKE '%Guarujá%'
           OR old_municipality_def NOT ILIKE '%Cubatão%'
           OR old_municipality_def NOT ILIKE '%Bertioga%'
           OR old_municipality_def NOT ILIKE '%Mongaguá%'
           OR old_municipality_def NOT ILIKE '%Itanhaém%'
           OR old_municipality_def NOT ILIKE '%Peruíbe%' THEN
            RAISE EXCEPTION 'The named legacy municipality constraint has an unexpected definition: %', old_municipality_def;
        END IF;
    END IF;

    -- Do not guess at or drop any similarly named/unrelated municipality check.
    SELECT conname INTO other_check_name
      FROM pg_constraint
     WHERE conrelid = 'public.noticias_sociais'::regclass
       AND contype = 'c'
       AND conname <> 'noticias_sociais_municipality_check'
       AND pg_get_constraintdef(oid, true) ILIKE '%municipality%'
       AND pg_get_constraintdef(oid, true) NOT ILIKE '%geographic_scope%'
     LIMIT 1;
    IF other_check_name IS NOT NULL THEN
        RAISE EXCEPTION 'Unexpected municipality check % requires manual review; no other constraint will be dropped', other_check_name;
    END IF;

    SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
      FROM pg_attribute a WHERE a.attrelid = 'public.noticias_sociais'::regclass
        AND a.attname = 'geographic_scope' AND NOT a.attisdropped;
    IF actual_type IS NULL THEN
        EXECUTE 'ALTER TABLE public.noticias_sociais ADD COLUMN geographic_scope VARCHAR(16)';
    ELSIF actual_type <> 'character varying(16)' THEN
        RAISE EXCEPTION 'Unexpected geographic_scope type: %', actual_type;
    END IF;

    SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
      FROM pg_attribute a WHERE a.attrelid = 'public.noticias_sociais'::regclass
        AND a.attname = 'state_code' AND NOT a.attisdropped;
    IF actual_type IS NULL THEN
        EXECUTE 'ALTER TABLE public.noticias_sociais ADD COLUMN state_code CHAR(2)';
    ELSIF actual_type <> 'character(2)' THEN
        RAISE EXCEPTION 'Unexpected state_code type: %', actual_type;
    END IF;

    SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
      FROM pg_attribute a WHERE a.attrelid = 'public.noticias_sociais'::regclass
        AND a.attname = 'social_relevance_score' AND NOT a.attisdropped;
    IF actual_type IS NULL THEN
        EXECUTE 'ALTER TABLE public.noticias_sociais ADD COLUMN social_relevance_score SMALLINT';
    ELSIF actual_type <> 'smallint' THEN
        RAISE EXCEPTION 'Unexpected social_relevance_score type: %', actual_type;
    END IF;

    SELECT pg_get_constraintdef(oid, true) INTO old_scope_def FROM pg_constraint
     WHERE conrelid = 'public.noticias_sociais'::regclass AND conname = 'ck_noticias_sociais_geographic_scope';
    IF old_scope_def IS NOT NULL AND (old_scope_def NOT ILIKE '%geographic_scope%'
       OR old_scope_def NOT ILIKE '%REGIONAL%' OR old_scope_def NOT ILIKE '%STATE%' OR old_scope_def NOT ILIKE '%NATIONAL%') THEN
        RAISE EXCEPTION 'Unexpected geographic-scope constraint definition: %', old_scope_def;
    END IF;
    SELECT pg_get_constraintdef(oid, true) INTO old_scope_def FROM pg_constraint
     WHERE conrelid = 'public.noticias_sociais'::regclass AND conname = 'ck_noticias_sociais_state_code';
    IF old_scope_def IS NOT NULL AND (old_scope_def NOT ILIKE '%state_code%'
       OR old_scope_def NOT ILIKE '%SP%' OR old_scope_def NOT ILIKE '%TO%') THEN
        RAISE EXCEPTION 'Unexpected state-code constraint definition: %', old_scope_def;
    END IF;
    SELECT pg_get_constraintdef(oid, true) INTO old_scope_def FROM pg_constraint
     WHERE conrelid = 'public.noticias_sociais'::regclass AND conname = 'ck_noticias_sociais_social_relevance';
    IF old_scope_def IS NOT NULL AND (old_scope_def NOT ILIKE '%social_relevance_score%'
       OR old_scope_def NOT ILIKE '%50%' OR old_scope_def NOT ILIKE '%0%') THEN
        RAISE EXCEPTION 'Unexpected social-relevance constraint definition: %', old_scope_def;
    END IF;

    IF old_municipality_def IS NOT NULL THEN
        ALTER TABLE public.noticias_sociais DROP CONSTRAINT noticias_sociais_municipality_check;
    END IF;
    ALTER TABLE public.noticias_sociais ALTER COLUMN municipality DROP NOT NULL;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.noticias_sociais'::regclass
                   AND conname = 'ck_noticias_sociais_geographic_scope') THEN
        ALTER TABLE public.noticias_sociais ADD CONSTRAINT ck_noticias_sociais_geographic_scope
            CHECK (geographic_scope IS NULL OR geographic_scope IN ('REGIONAL', 'STATE', 'NATIONAL'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.noticias_sociais'::regclass
                   AND conname = 'ck_noticias_sociais_state_code') THEN
        ALTER TABLE public.noticias_sociais ADD CONSTRAINT ck_noticias_sociais_state_code
            CHECK (state_code IS NULL OR state_code IN ('AC','AL','AP','AM','BA','CE','DF','ES','GO','MA','MT','MS','MG','PA','PB','PR','PE','PI','RJ','RN','RS','RO','RR','SC','SP','SE','TO'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.noticias_sociais'::regclass
                   AND conname = 'ck_noticias_sociais_social_relevance') THEN
        ALTER TABLE public.noticias_sociais ADD CONSTRAINT ck_noticias_sociais_social_relevance
            CHECK (social_relevance_score IS NULL OR social_relevance_score BETWEEN 0 AND 50);
    END IF;

    -- Drop only this migration's known older predicate and replace it with a NULL-safe definition.
    ALTER TABLE public.noticias_sociais DROP CONSTRAINT IF EXISTS ck_noticias_sociais_scope_consistency;
    ALTER TABLE public.noticias_sociais ADD CONSTRAINT ck_noticias_sociais_scope_consistency
        CHECK (
            geographic_scope IS NULL
            OR (
                geographic_scope = 'REGIONAL'
                AND municipality IS NOT NULL
                AND municipality IN ('Santos','São Vicente','Praia Grande','Guarujá','Cubatão','Bertioga','Mongaguá','Itanhaém','Peruíbe')
                AND state_code IS NOT NULL
                AND state_code = 'SP'
            )
            OR (
                geographic_scope = 'STATE'
                AND state_code IS NOT NULL
                AND state_code IN ('AC','AL','AP','AM','BA','CE','DF','ES','GO','MA','MT','MS','MG','PA','PB','PR','PE','PI','RJ','RN','RS','RO','RR','SC','SP','SE','TO')
            )
            OR (
                geographic_scope = 'NATIONAL'
                AND (municipality IS NULL OR BTRIM(municipality) <> '')
                AND (state_code IS NULL OR state_code IN ('AC','AL','AP','AM','BA','CE','DF','ES','GO','MA','MT','MS','MG','PA','PB','PR','PE','PI','RJ','RN','RS','RO','RR','SC','SP','SE','TO'))
            )
        );

    index_oid := to_regclass('public.ix_noticias_sociais_public_rank');
    IF index_oid IS NULL THEN
        EXECUTE 'CREATE INDEX ix_noticias_sociais_public_rank ON public.noticias_sociais (relevance_score DESC, published_at DESC, id DESC) WHERE status = ''PUBLISHED''';
    ELSE
        SELECT pg_get_indexdef(index_oid) INTO index_def;
        IF index_def NOT ILIKE '%relevance_score DESC, published_at DESC, id DESC%'
           OR index_def NOT ILIKE '%PUBLISHED%' THEN
            RAISE EXCEPTION 'Existing public ranking index has an unexpected definition: %', index_def;
        END IF;
    END IF;

    index_oid := to_regclass('public.ix_noticias_sociais_public_chronological');
    IF index_oid IS NULL THEN
        EXECUTE 'CREATE INDEX ix_noticias_sociais_public_chronological ON public.noticias_sociais (published_at DESC, id DESC) WHERE status = ''PUBLISHED''';
    ELSE
        SELECT pg_get_indexdef(index_oid) INTO index_def;
        IF index_def NOT ILIKE '%published_at DESC, id DESC%' OR index_def NOT ILIKE '%PUBLISHED%' THEN
            RAISE EXCEPTION 'Existing chronological index has an unexpected definition: %', index_def;
        END IF;
    END IF;
END $$;

COMMIT;
