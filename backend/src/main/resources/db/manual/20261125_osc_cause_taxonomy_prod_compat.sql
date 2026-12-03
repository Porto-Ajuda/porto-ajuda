-- Porto Ajuda: minimal cause taxonomy hotfix for the verified PostgreSQL 17 baseline.
-- MANUAL ONLY. Do not run without a separately approved production change window.
-- Replaces only the two legacy cause CHECK constraints. It does not modify rows,
-- add indexes/tables, or install the separate 20261124 preferences feature.
-- After this hotfix, use a separately reviewed preferences migration; do not run
-- 20261124_recommendation_cause_taxonomy.sql unchanged (its cause preflight is stale).

BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '5min';

LOCK TABLE public.osc_causas IN ACCESS EXCLUSIVE MODE;

CREATE TEMP TABLE pa_expected_osc_cause_constraints (
    causa VARCHAR(255),
    causa_principal VARCHAR(50),
    CONSTRAINT expected_legacy_causa CHECK (
        causa = ANY (ARRAY[
            'EDUCACAO'::VARCHAR,'SAUDE'::VARCHAR,'MEIO_AMBIENTE'::VARCHAR,
            'ANIMAIS'::VARCHAR,'INCLUSAO_SOCIAL'::VARCHAR,'ESPORTE'::VARCHAR,
            'CULTURA'::VARCHAR,'COMBATE_POBREZA'::VARCHAR
        ]::VARCHAR[])
    ),
    CONSTRAINT expected_legacy_principal CHECK (
        causa_principal = ANY (ARRAY[
            'EDUCACAO'::VARCHAR,'SAUDE'::VARCHAR,'MEIO_AMBIENTE'::VARCHAR,
            'ANIMAIS'::VARCHAR,'INCLUSAO_SOCIAL'::VARCHAR,'ESPORTE'::VARCHAR,
            'CULTURA'::VARCHAR,'COMBATE_POBREZA'::VARCHAR
        ]::VARCHAR[])
    ),
    CONSTRAINT expected_extended_causa CHECK (
        causa IS NULL OR causa IN (
            'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
            'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
            'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
            'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
            'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'
        )
    ),
    CONSTRAINT expected_extended_principal CHECK (
        causa_principal IS NULL OR causa_principal IN (
            'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
            'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
            'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
            'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
            'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'
        )
    )
) ON COMMIT DROP;

-- Snapshot the full multiset of relationships. Postflight compares every value,
-- including duplicate rows, so a DDL/event-trigger side effect cannot go unnoticed.
CREATE TEMP TABLE pa_osc_causas_snapshot ON COMMIT DROP AS
SELECT id_osc, causa, causa_principal FROM public.osc_causas;

DO $preflight$
DECLARE
    v_expected_table OID;
    v_id_osc_attnum SMALLINT;
    v_causa_attnum SMALLINT;
    v_principal_attnum SMALLINT;
    v_column_attnum SMALLINT;
    v_actual_definition TEXT;
    v_expected_definition TEXT;
    v_constraint_type "char";
    v_constraint_validated BOOLEAN;
    v_constraint_columns SMALLINT[];
    v_check RECORD;
BEGIN
    IF to_regclass('public.oscs') IS NULL
       OR to_regclass('public.osc_causas') IS NULL THEN
        RAISE EXCEPTION 'Preflight: public.oscs/public.osc_causas ausente.';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
         WHERE table_schema='public' AND table_name='oscs'
           AND column_name='id' AND data_type='integer'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
         WHERE table_schema='public' AND table_name='osc_causas'
           AND column_name='id_osc' AND data_type='integer' AND is_nullable='NO'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
         WHERE table_schema='public' AND table_name='osc_causas'
           AND column_name='causa' AND data_type='character varying'
           AND character_maximum_length=255 AND is_nullable='YES'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
         WHERE table_schema='public' AND table_name='osc_causas'
           AND column_name='causa_principal' AND data_type='character varying'
           AND character_maximum_length=50 AND is_nullable='YES'
    ) THEN
        RAISE EXCEPTION 'Preflight: tipos/comprimentos/nullability nao correspondem a osc_causas(id_osc INTEGER NOT NULL, causa VARCHAR(255), causa_principal VARCHAR(50)).';
    END IF;

    SELECT attnum INTO v_id_osc_attnum FROM pg_attribute
     WHERE attrelid='public.osc_causas'::regclass AND attname='id_osc' AND NOT attisdropped;
    SELECT attnum INTO v_causa_attnum FROM pg_attribute
     WHERE attrelid='public.osc_causas'::regclass AND attname='causa' AND NOT attisdropped;
    SELECT attnum INTO v_principal_attnum FROM pg_attribute
     WHERE attrelid='public.osc_causas'::regclass AND attname='causa_principal' AND NOT attisdropped;

    IF NOT EXISTS (
        SELECT 1
          FROM pg_constraint c
          JOIN pg_attribute fk_col ON fk_col.attrelid=c.conrelid
                                  AND fk_col.attname='id_osc' AND NOT fk_col.attisdropped
          JOIN pg_attribute pk_col ON pk_col.attrelid=c.confrelid
                                  AND pk_col.attname='id' AND NOT pk_col.attisdropped
         WHERE c.conrelid='public.osc_causas'::regclass
           AND c.confrelid='public.oscs'::regclass
           AND c.contype='f' AND c.convalidated
           AND c.conkey=ARRAY[fk_col.attnum]::SMALLINT[]
           AND c.confkey=ARRAY[pk_col.attnum]::SMALLINT[]
    ) THEN
        RAISE EXCEPTION 'Preflight: FK validada osc_causas.id_osc -> oscs.id ausente.';
    END IF;

    SELECT c.oid INTO v_expected_table
      FROM pg_class c
     WHERE c.relnamespace=pg_my_temp_schema()
       AND c.relname='pa_expected_osc_cause_constraints';
    IF v_expected_table IS NULL THEN
        RAISE EXCEPTION 'Preflight: tabela temporaria de verificacao indisponivel.';
    END IF;

    -- The two exact legacy CHECKs observed in production are the only CHECKs
    -- this hotfix is allowed to replace.
    FOR v_check IN
        SELECT * FROM (VALUES
            ('osc_causas_causa_check','causa','expected_legacy_causa'),
            ('osc_causas_causa_principal_check','causa_principal','expected_legacy_principal')
        ) AS checks(actual_name,column_name,expected_name)
    LOOP
        v_column_attnum := CASE v_check.column_name
            WHEN 'causa' THEN v_causa_attnum
            WHEN 'causa_principal' THEN v_principal_attnum
        END;
        SELECT c.contype,c.convalidated,c.conkey,pg_get_expr(c.conbin,c.conrelid)
          INTO v_constraint_type,v_constraint_validated,v_constraint_columns,v_actual_definition
          FROM pg_constraint c
         WHERE c.conrelid='public.osc_causas'::regclass
           AND c.conname=v_check.actual_name;
        IF v_constraint_type IS DISTINCT FROM 'c'::"char"
           OR v_constraint_validated IS DISTINCT FROM TRUE
           OR v_constraint_columns IS DISTINCT FROM ARRAY[v_column_attnum]::SMALLINT[] THEN
            RAISE EXCEPTION 'Preflight: CHECK legado ausente/alterado: %.',v_check.actual_name;
        END IF;
        SELECT pg_get_expr(c.conbin,c.conrelid) INTO v_expected_definition
          FROM pg_constraint c
         WHERE c.conrelid=v_expected_table AND c.conname=v_check.expected_name;
        IF regexp_replace(v_actual_definition,'[[:space:]]+','','g')
             IS DISTINCT FROM regexp_replace(v_expected_definition,'[[:space:]]+','','g') THEN
            RAISE EXCEPTION 'Preflight: expressao/valores inesperados em %.',v_check.actual_name;
        END IF;
    END LOOP;

    IF EXISTS (
        SELECT 1 FROM pg_constraint c
         WHERE c.conrelid='public.osc_causas'::regclass AND c.contype='c'
           AND c.conname NOT IN ('osc_causas_causa_check','osc_causas_causa_principal_check')
           AND c.conkey && ARRAY[v_causa_attnum,v_principal_attnum]::SMALLINT[]
    ) THEN
        RAISE EXCEPTION 'Preflight: CHECK adicional sobre causa detectado; revise o schema.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM pg_constraint c
         WHERE c.conrelid='public.osc_causas'::regclass
           AND c.conname IN ('ck_osc_causas_causa','ck_osc_causas_principal')
    ) THEN
        RAISE EXCEPTION 'Preflight: constraint de destino ja existe; migration nao e reaplicavel.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.osc_causas
         WHERE (causa IS NOT NULL AND causa NOT IN (
             'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
             'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
             'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
             'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
             'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'))
            OR (causa_principal IS NOT NULL AND causa_principal NOT IN (
             'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
             'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
             'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
             'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
             'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'))
    ) THEN
        RAISE EXCEPTION 'Preflight: dados existentes fora dos 18 valores Java; nenhuma alteracao aplicada.';
    END IF;
END
$preflight$;

ALTER TABLE public.osc_causas
    DROP CONSTRAINT osc_causas_causa_check,
    DROP CONSTRAINT osc_causas_causa_principal_check,
    ADD CONSTRAINT ck_osc_causas_causa CHECK (
        causa IS NULL OR causa IN (
            'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
            'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
            'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
            'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
            'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'
        )
    ),
    ADD CONSTRAINT ck_osc_causas_principal CHECK (
        causa_principal IS NULL OR causa_principal IN (
            'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
            'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
            'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
            'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
            'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'
        )
    );

DO $postflight$
DECLARE
    v_expected_table OID;
    v_causa_attnum SMALLINT;
    v_principal_attnum SMALLINT;
    v_actual_definition TEXT;
    v_expected_definition TEXT;
    v_constraint_columns SMALLINT[];
    v_check RECORD;
BEGIN
    SELECT c.oid INTO v_expected_table FROM pg_class c
     WHERE c.relnamespace=pg_my_temp_schema()
       AND c.relname='pa_expected_osc_cause_constraints';
    SELECT attnum INTO v_causa_attnum FROM pg_attribute
     WHERE attrelid='public.osc_causas'::regclass AND attname='causa' AND NOT attisdropped;
    SELECT attnum INTO v_principal_attnum FROM pg_attribute
     WHERE attrelid='public.osc_causas'::regclass AND attname='causa_principal' AND NOT attisdropped;

    IF EXISTS (
        SELECT 1 FROM pg_constraint c
         WHERE c.conrelid='public.osc_causas'::regclass
           AND c.conname IN ('osc_causas_causa_check','osc_causas_causa_principal_check')
    ) THEN
        RAISE EXCEPTION 'Postflight: CHECKs legados ainda estao presentes.';
    END IF;

    FOR v_check IN
        SELECT * FROM (VALUES
            ('ck_osc_causas_causa','causa','expected_extended_causa'),
            ('ck_osc_causas_principal','causa_principal','expected_extended_principal')
        ) AS checks(actual_name,column_name,expected_name)
    LOOP
        SELECT pg_get_expr(c.conbin,c.conrelid),c.conkey
          INTO v_actual_definition,v_constraint_columns
          FROM pg_constraint c
         WHERE c.conrelid='public.osc_causas'::regclass
           AND c.conname=v_check.actual_name AND c.contype='c' AND c.convalidated;
        SELECT pg_get_expr(c.conbin,c.conrelid) INTO v_expected_definition
          FROM pg_constraint c
         WHERE c.conrelid=v_expected_table AND c.conname=v_check.expected_name;
        IF v_actual_definition IS NULL
           OR regexp_replace(v_actual_definition,'[[:space:]]+','','g')
                IS DISTINCT FROM regexp_replace(v_expected_definition,'[[:space:]]+','','g') THEN
            RAISE EXCEPTION 'Postflight: CHECK ausente ou diferente: %.',v_check.actual_name;
        END IF;
        IF (v_check.column_name='causa' AND v_constraint_columns IS DISTINCT FROM ARRAY[v_causa_attnum]::SMALLINT[])
           OR (v_check.column_name='causa_principal' AND v_constraint_columns IS DISTINCT FROM ARRAY[v_principal_attnum]::SMALLINT[]) THEN
            RAISE EXCEPTION 'Postflight: CHECK depende de coluna inesperada: %.',v_check.actual_name;
        END IF;
    END LOOP;

    IF EXISTS (
        SELECT 1 FROM (
            (SELECT id_osc,causa,causa_principal FROM public.osc_causas
             EXCEPT ALL
             SELECT id_osc,causa,causa_principal FROM pg_temp.pa_osc_causas_snapshot)
            UNION ALL
            (SELECT id_osc,causa,causa_principal FROM pg_temp.pa_osc_causas_snapshot
             EXCEPT ALL
             SELECT id_osc,causa,causa_principal FROM public.osc_causas)
        ) changed_relationships
    ) THEN
        RAISE EXCEPTION 'Postflight: relacoes de causa foram alteradas; transacao sera revertida.';
    END IF;
END
$postflight$;

COMMIT;
