-- READ ONLY. Run after manually applying the approved migration sequence.
BEGIN TRANSACTION READ ONLY;

SELECT current_database() AS database_name,
       current_user AS effective_role,
       current_setting('transaction_read_only') AS transaction_read_only;

SELECT EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
       AND column_name = 'publication_mode' AND data_type = 'character varying' AND character_maximum_length = 32
) AS publication_mode_column_ok,
EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
       AND column_name = 'submission_method' AND data_type = 'character varying' AND character_maximum_length = 32
) AS submission_method_column_ok,
EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
       AND column_name = 'source_class' AND data_type = 'character varying' AND character_maximum_length = 40
) AS source_class_column_ok,
EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
       AND column_name = 'geographic_scope' AND data_type = 'character varying' AND character_maximum_length = 16
) AS geographic_scope_column_ok,
EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
       AND column_name = 'state_code' AND data_type = 'character' AND character_maximum_length = 2
) AS state_code_column_ok,
EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
       AND column_name = 'social_relevance_score' AND data_type = 'smallint'
) AS social_relevance_score_column_ok,
EXISTS (
    SELECT 1 FROM information_schema.columns
     WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
       AND column_name = 'municipality' AND is_nullable = 'YES'
) AS municipality_nullable_for_new_scopes;

SELECT conname, contype, convalidated, pg_get_constraintdef(oid, true) AS definition
  FROM pg_constraint
 WHERE conrelid = 'public.noticias_sociais'::regclass
 ORDER BY conname;

SELECT NOT EXISTS (
    SELECT 1 FROM pg_constraint
     WHERE conrelid = 'public.noticias_sociais'::regclass
       AND conname = 'noticias_sociais_municipality_check'
) AS legacy_municipality_allowlist_removed,
EXISTS (
    SELECT 1 FROM pg_constraint
     WHERE conrelid = 'public.noticias_sociais'::regclass
       AND conname = 'ck_noticias_sociais_scope_consistency'
       AND convalidated
) AS null_safe_scope_constraint_validated;

SELECT indexname, indexdef
  FROM pg_indexes
 WHERE schemaname = 'public' AND tablename = 'noticias_sociais'
 ORDER BY indexname;

SELECT EXISTS (
    SELECT 1 FROM pg_indexes
     WHERE schemaname = 'public' AND tablename = 'noticias_sociais'
       AND indexname = 'ix_noticias_sociais_public_chronological'
       AND indexdef ILIKE '%published_at DESC, id DESC%'
       AND indexdef ILIKE '%PUBLISHED%'
) AS chronological_public_index_ok;

SELECT n.nspname AS schema_name, c.relname AS table_name,
       pg_get_userbyid(c.relowner) AS owner,
       c.relrowsecurity AS rls_enabled,
       c.relforcerowsecurity AS force_rls
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname = 'public'
   AND c.relname IN ('noticias_sociais', 'noticias_sociais_refresh_state', 'noticias_sociais_refresh_runs')
 ORDER BY c.relname;

SELECT grantee, privilege_type, is_grantable
  FROM information_schema.role_table_grants
 WHERE table_schema = 'public'
   AND table_name IN ('noticias_sociais', 'noticias_sociais_refresh_state', 'noticias_sociais_refresh_runs')
 ORDER BY table_name, grantee, privilege_type;

-- Historical rows whose stored discovery expiry is past remain eligible for public history if PUBLISHED.
SELECT status, count(*) AS row_count,
       count(*) FILTER (WHERE expires_at <= clock_timestamp()) AS past_legacy_expiry_count,
       count(*) FILTER (WHERE published_at < clock_timestamp() - INTERVAL '7 days') AS older_than_discovery_window
  FROM public.noticias_sociais
 GROUP BY status
 ORDER BY status;

SELECT count(*) AS total_article_rows,
       count(*) FILTER (WHERE status = 'EXPIRED') AS expired_status_rows,
       count(*) FILTER (WHERE status = 'PUBLISHED' AND published_at < clock_timestamp() - INTERVAL '7 days') AS old_published_rows
  FROM public.noticias_sociais;

ROLLBACK;
