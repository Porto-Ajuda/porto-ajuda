-- READ ONLY. Run before any social-news migration; returns metadata and aggregate counts only.
BEGIN TRANSACTION READ ONLY;

SELECT current_database() AS database_name,
       current_user AS effective_role,
       current_schema() AS current_schema,
       current_setting('transaction_read_only') AS transaction_read_only;

SELECT n.nspname AS schema_name, c.relname AS table_name,
       pg_get_userbyid(c.relowner) AS owner,
       c.relrowsecurity AS rls_enabled,
       c.relforcerowsecurity AS force_rls
  FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
 WHERE n.nspname = 'public'
   AND c.relname IN ('noticias_sociais', 'noticias_sociais_refresh_state', 'noticias_sociais_refresh_runs')
 ORDER BY c.relname;

SELECT table_name, column_name, data_type, udt_name, character_maximum_length,
       numeric_precision, is_nullable, column_default
  FROM information_schema.columns
 WHERE table_schema = 'public'
   AND table_name IN ('noticias_sociais', 'noticias_sociais_refresh_state', 'noticias_sociais_refresh_runs')
 ORDER BY table_name, ordinal_position;

SELECT conname, contype, convalidated, pg_get_constraintdef(oid, true) AS definition
  FROM pg_constraint
 WHERE conrelid = 'public.noticias_sociais'::regclass
 ORDER BY conname;

SELECT indexname, indexdef
  FROM pg_indexes
 WHERE schemaname = 'public' AND tablename = 'noticias_sociais'
 ORDER BY indexname;

SELECT grantee, privilege_type, is_grantable
  FROM information_schema.role_table_grants
 WHERE table_schema = 'public'
   AND table_name IN ('noticias_sociais', 'noticias_sociais_refresh_state', 'noticias_sociais_refresh_runs')
 ORDER BY table_name, grantee, privilege_type;

-- Aggregate only: no article fields or article contents are returned.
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
