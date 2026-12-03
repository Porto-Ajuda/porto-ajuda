-- Read-only pre/post verification for 20261130_schema_sync_pending.sql.
-- Safe for Supabase SQL Editor. This file contains SELECT statements only.

BEGIN READ ONLY;

-- PRE-EXECUTION: database/session mode and prerequisites; no role names or secrets.
SELECT current_database() AS database_name,
       current_setting('transaction_read_only') AS transaction_read_only,
       has_schema_privilege(current_user,'public','CREATE') AS current_role_can_create_public_objects,
       has_table_privilege(current_user,'public.sessoes_usuario','REFERENCES') AS current_role_can_reference_sessions,
       has_table_privilege(current_user,'public.usuarios','REFERENCES') AS current_role_can_reference_users,
       (SELECT current_user=pg_get_userbyid(relowner)
          FROM pg_class WHERE oid='public.sessoes_usuario'::regclass) AS current_role_owns_session_table,
       (SELECT current_user=pg_get_userbyid(relowner)
          FROM pg_class WHERE oid='public.admin_auth_controls'::regclass) AS current_role_owns_auth_controls;

-- PRE-EXECUTION: expected new relations should be absent. If any is present,
-- stop; do not rerun the consolidated DDL or recreate/replace the relation.
WITH expected(table_name) AS (
    VALUES ('usuario_causas_preferidas'),('noticias_sociais'),
           ('noticias_sociais_refresh_state'),('noticias_sociais_refresh_runs'),
           ('usuario_aceites'),('sessoes_usuario_refresh_consumidos')
)
SELECT table_name, to_regclass('public.'||table_name) IS NOT NULL AS already_exists
  FROM expected ORDER BY table_name;

-- PRE-EXECUTION: the taxonomy compatibility migration must already be present.
SELECT conname, convalidated, pg_get_constraintdef(oid) AS definition
  FROM pg_constraint
 WHERE conrelid='public.osc_causas'::regclass
   AND conname IN ('ck_osc_causas_causa','ck_osc_causas_principal')
 ORDER BY conname;

-- COMPATIBILITY WARNING: this is existing schema ACL state, not changed by the
-- consolidated migration. Review Supabase REST exposure separately before prod.
SELECT c.relname AS table_name,
       c.relrowsecurity AS row_level_security_enabled,
       has_table_privilege('anon',c.oid,'SELECT') AS anon_can_select,
       has_table_privilege('authenticated',c.oid,'SELECT') AS authenticated_can_select
  FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
 WHERE n.nspname='public' AND c.relkind='r'
   AND c.relname IN ('usuarios','sessoes_usuario')
 ORDER BY c.relname;

COMMIT;

-- POST-EXECUTION: required relations and column definitions.
SELECT table_name, column_name, data_type, is_nullable, character_maximum_length
  FROM information_schema.columns
 WHERE table_schema='public'
   AND table_name IN ('usuario_causas_preferidas','noticias_sociais',
       'noticias_sociais_refresh_state','noticias_sociais_refresh_runs',
       'usuario_aceites','sessoes_usuario_refresh_consumidos')
 ORDER BY table_name, ordinal_position;

-- POST-EXECUTION: PKs, unique/check constraints and FKs (including deletion behavior).
SELECT t.relname AS table_name, c.conname, c.contype, c.convalidated,
       pg_get_constraintdef(c.oid) AS definition
  FROM pg_constraint c
  JOIN pg_class t ON t.oid=c.conrelid
  JOIN pg_namespace n ON n.oid=t.relnamespace
 WHERE n.nspname='public'
   AND t.relname IN ('usuario_causas_preferidas','noticias_sociais',
       'noticias_sociais_refresh_state','noticias_sociais_refresh_runs',
       'usuario_aceites','sessoes_usuario_refresh_consumidos')
 ORDER BY t.relname, c.conname;

-- POST-EXECUTION: supporting indexes and uniqueness.
SELECT tablename, indexname, indexdef
  FROM pg_indexes
 WHERE schemaname='public'
   AND tablename IN ('usuario_causas_preferidas','noticias_sociais',
       'noticias_sociais_refresh_state','noticias_sociais_refresh_runs',
       'usuario_aceites','sessoes_usuario_refresh_consumidos')
 ORDER BY tablename, indexname;

-- POST-EXECUTION: new tables should be RLS-protected from REST roles while
-- the JDBC backend role retains access. No existing-table ACL is modified.
SELECT c.relname AS table_name, c.relrowsecurity AS rls_enabled,
       has_table_privilege('anon',c.oid,'SELECT') AS anon_can_select,
       has_table_privilege('authenticated',c.oid,'SELECT') AS authenticated_can_select,
       has_table_privilege(current_user,c.oid,'SELECT') AS backend_can_select,
       has_table_privilege(current_user,c.oid,'INSERT') AS backend_can_insert
  FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
 WHERE n.nspname='public' AND c.relkind='r'
   AND c.relname IN ('usuario_causas_preferidas','noticias_sociais',
       'noticias_sociais_refresh_state','noticias_sociais_refresh_runs',
       'usuario_aceites','sessoes_usuario_refresh_consumidos')
 ORDER BY c.relname;

-- POST-EXECUTION: the worker's singleton lease row is a system record, not user data.
SELECT EXISTS (SELECT 1 FROM public.noticias_sociais_refresh_state WHERE id=1)
       AS refresh_state_seeded;
