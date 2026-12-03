-- Read-only postflight for 20261125_osc_cause_taxonomy_prod_compat.sql.
-- Run before reopening NGO registration traffic so the relationship fingerprint
-- can be compared with the exact pre-migration production baseline.
BEGIN;
SET TRANSACTION READ ONLY;

SELECT current_setting('server_version') AS server_version,
       current_database() AS database_name,
       current_setting('transaction_read_only') AS transaction_read_only;

SELECT column_name, data_type, character_maximum_length, is_nullable
  FROM information_schema.columns
 WHERE table_schema='public' AND table_name='osc_causas'
 ORDER BY ordinal_position;

WITH required_cause(value) AS (
    VALUES
      ('EDUCACAO'),('SAUDE'),('MEIO_AMBIENTE'),('ANIMAIS'),('INCLUSAO_SOCIAL'),
      ('ESPORTE'),('CULTURA'),('COMBATE_POBREZA'),('COMBATE_FOME'),
      ('CRIANCAS_ADOLESCENTES'),('IDOSOS'),('MORADIA'),('PESSOAS_COM_DEFICIENCIA'),
      ('APOIO_MULHERES'),('CULTURA_ESPORTE'),('AJUDA_HUMANITARIA_EMERGENCIAS'),
      ('ASSISTENCIA_SOCIAL'),('DIREITOS_HUMANOS_CIDADANIA')
), cause_checks AS (
    SELECT c.conname, c.convalidated, a.attname AS column_name,
           pg_get_constraintdef(c.oid) AS definition
      FROM pg_constraint c
      JOIN pg_attribute a
        ON a.attrelid=c.conrelid AND a.attnum=c.conkey[1]
     WHERE c.conrelid='public.osc_causas'::regclass
       AND c.contype='c'
       AND c.conname IN ('ck_osc_causas_causa','ck_osc_causas_principal')
)
SELECT checks.conname, checks.column_name, checks.convalidated,
       count(*) FILTER (
           WHERE position(quote_literal(required.value) IN checks.definition)=0
       ) AS required_values_missing
  FROM cause_checks checks
 CROSS JOIN required_cause required
 GROUP BY checks.conname, checks.column_name, checks.convalidated
 ORDER BY checks.conname;

SELECT conname, contype, convalidated, pg_get_constraintdef(oid) AS definition
  FROM pg_constraint
 WHERE conrelid='public.osc_causas'::regclass
 ORDER BY conname;

SELECT count(*) AS legacy_cause_checks_remaining
  FROM pg_constraint
 WHERE conrelid='public.osc_causas'::regclass
   AND conname IN ('osc_causas_causa_check','osc_causas_causa_principal_check');

SELECT count(*) AS indexes_on_osc_causas
  FROM pg_indexes
 WHERE schemaname='public' AND tablename='osc_causas';

SELECT count(*) AS relationships,
       count(DISTINCT id_osc) AS ngos,
       count(*) FILTER (WHERE causa IS NOT NULL AND causa NOT IN (
           'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
           'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
           'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
           'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
           'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'
       )) AS invalid_secondary_values,
       count(*) FILTER (WHERE causa_principal IS NOT NULL AND causa_principal NOT IN (
           'EDUCACAO','SAUDE','MEIO_AMBIENTE','ANIMAIS','INCLUSAO_SOCIAL',
           'ESPORTE','CULTURA','COMBATE_POBREZA','COMBATE_FOME',
           'CRIANCAS_ADOLESCENTES','IDOSOS','MORADIA','PESSOAS_COM_DEFICIENCIA',
           'APOIO_MULHERES','CULTURA_ESPORTE','AJUDA_HUMANITARIA_EMERGENCIAS',
           'ASSISTENCIA_SOCIAL','DIREITOS_HUMANOS_CIDADANIA'
       )) AS invalid_principal_values,
       md5(coalesce(string_agg(
           coalesce(id_osc::text,'<NULL>')||chr(31)||coalesce(causa,'<NULL>')||chr(31)||coalesce(causa_principal,'<NULL>'),
           chr(30) ORDER BY id_osc,causa NULLS FIRST,causa_principal NULLS FIRST
       ),'')) AS relationship_fingerprint,
       md5(coalesce(string_agg(
           coalesce(id_osc::text,'<NULL>')||chr(31)||coalesce(causa,'<NULL>')||chr(31)||coalesce(causa_principal,'<NULL>'),
           chr(30) ORDER BY id_osc,causa NULLS FIRST,causa_principal NULLS FIRST
       ),''))='46416f0cc2ba6b35d4e576d261aafda7' AS matches_pre_migration_production
  FROM public.osc_causas;

SELECT count(*) AS duplicate_secondary_groups
  FROM (SELECT id_osc,causa FROM public.osc_causas
         WHERE causa IS NOT NULL GROUP BY id_osc,causa HAVING count(*)>1) d;
SELECT count(*) AS multiple_null_secondary_groups
  FROM (SELECT id_osc FROM public.osc_causas
         WHERE causa IS NULL GROUP BY id_osc HAVING count(*)>1) d;
SELECT count(*) AS inconsistent_principal_groups
  FROM (SELECT id_osc FROM public.osc_causas
         WHERE causa_principal IS NOT NULL GROUP BY id_osc
        HAVING count(DISTINCT causa_principal)>1) d;
SELECT count(*) AS orphan_relationships
  FROM public.osc_causas c LEFT JOIN public.oscs o ON o.id=c.id_osc
 WHERE o.id IS NULL;

ROLLBACK;
