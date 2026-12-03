-- Add provenance for manually curated references. Manual execution only.
-- Existing rows remain NULL; no historical rights or submission method is fabricated.
-- Run after 20261128_noticias_sociais.sql and the read-only preflight.
BEGIN;

DO $$
DECLARE
    actual_type TEXT;
    actual_def TEXT;
    constraint_name TEXT;
BEGIN
    IF to_regclass('public.noticias_sociais') IS NULL THEN
        RAISE EXCEPTION 'Required table public.noticias_sociais is missing; run the base migration first';
    END IF;

    -- Validate an existing column before treating it as already migrated.
    SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
      FROM pg_attribute a
     WHERE a.attrelid = 'public.noticias_sociais'::regclass
       AND a.attname = 'publication_mode' AND NOT a.attisdropped;
    IF actual_type IS NULL THEN
        EXECUTE 'ALTER TABLE public.noticias_sociais ADD COLUMN publication_mode VARCHAR(32)';
    ELSIF actual_type <> 'character varying(32)' THEN
        RAISE EXCEPTION 'Unexpected publication_mode type: %', actual_type;
    END IF;

    SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
      FROM pg_attribute a
     WHERE a.attrelid = 'public.noticias_sociais'::regclass
       AND a.attname = 'submission_method' AND NOT a.attisdropped;
    IF actual_type IS NULL THEN
        EXECUTE 'ALTER TABLE public.noticias_sociais ADD COLUMN submission_method VARCHAR(32)';
    ELSIF actual_type <> 'character varying(32)' THEN
        RAISE EXCEPTION 'Unexpected submission_method type: %', actual_type;
    END IF;

    SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
      FROM pg_attribute a
     WHERE a.attrelid = 'public.noticias_sociais'::regclass
       AND a.attname = 'source_class' AND NOT a.attisdropped;
    IF actual_type IS NULL THEN
        EXECUTE 'ALTER TABLE public.noticias_sociais ADD COLUMN source_class VARCHAR(40)';
    ELSIF actual_type <> 'character varying(40)' THEN
        RAISE EXCEPTION 'Unexpected source_class type: %', actual_type;
    END IF;

    FOREACH constraint_name IN ARRAY ARRAY[
        'ck_noticias_sociais_publication_mode',
        'ck_noticias_sociais_submission_method',
        'ck_noticias_sociais_source_class'
    ] LOOP
        SELECT pg_get_constraintdef(oid, true) INTO actual_def
          FROM pg_constraint
         WHERE conrelid = 'public.noticias_sociais'::regclass AND conname = constraint_name;
        IF actual_def IS NOT NULL THEN
            IF (constraint_name = 'ck_noticias_sociais_publication_mode'
                    AND (actual_def NOT ILIKE '%publication_mode%' OR actual_def NOT ILIKE '%LICENSED_REPRODUCTION%'
                         OR actual_def NOT ILIKE '%REFERENCE_ONLY%' OR actual_def NOT ILIKE '%IS NULL%'))
               OR (constraint_name = 'ck_noticias_sociais_submission_method'
                    AND (actual_def NOT ILIKE '%submission_method%' OR actual_def NOT ILIKE '%RSS_ATOM%'
                         OR actual_def NOT ILIKE '%MANUAL_EDITORIAL%' OR actual_def NOT ILIKE '%IS NULL%'))
               OR (constraint_name = 'ck_noticias_sociais_source_class'
                    AND (actual_def NOT ILIKE '%source_class%' OR actual_def NOT ILIKE '%LICENSED_JOURNALISTIC%'
                         OR actual_def NOT ILIKE '%OFFICIAL_INSTITUTIONAL%' OR actual_def NOT ILIKE '%IS NULL%')) THEN
                RAISE EXCEPTION 'Constraint % exists with an unexpected definition: %', constraint_name, actual_def;
            END IF;
        END IF;
        actual_def := NULL;
    END LOOP;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.noticias_sociais'::regclass
                   AND conname = 'ck_noticias_sociais_publication_mode') THEN
        ALTER TABLE public.noticias_sociais ADD CONSTRAINT ck_noticias_sociais_publication_mode
            CHECK (publication_mode IS NULL OR publication_mode IN ('LICENSED_REPRODUCTION', 'REFERENCE_ONLY'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.noticias_sociais'::regclass
                   AND conname = 'ck_noticias_sociais_submission_method') THEN
        ALTER TABLE public.noticias_sociais ADD CONSTRAINT ck_noticias_sociais_submission_method
            CHECK (submission_method IS NULL OR submission_method IN ('RSS_ATOM', 'MANUAL_EDITORIAL'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.noticias_sociais'::regclass
                   AND conname = 'ck_noticias_sociais_source_class') THEN
        ALTER TABLE public.noticias_sociais ADD CONSTRAINT ck_noticias_sociais_source_class
            CHECK (source_class IS NULL OR source_class IN ('LICENSED_JOURNALISTIC', 'OFFICIAL_INSTITUTIONAL'));
    END IF;
END $$;

COMMIT;
