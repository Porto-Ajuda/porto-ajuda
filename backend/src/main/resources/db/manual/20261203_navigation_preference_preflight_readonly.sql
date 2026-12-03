-- Read-only preflight. Run against the development database before the migration.
SELECT current_database() AS database_name, current_user AS effective_role;

SELECT table_schema, table_name, column_name, data_type, character_maximum_length,
       is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name = 'preferencias_acessibilidade'
  AND column_name = 'aplicativo_navegacao';

SELECT conname, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE conrelid = to_regclass('public.preferencias_acessibilidade')
  AND conname = 'ck_preferencias_acessibilidade_aplicativo_navegacao';

SELECT c.relrowsecurity AS rls_enabled, c.relforcerowsecurity AS force_rls,
       pg_get_userbyid(c.relowner) AS table_owner
FROM pg_class c
WHERE c.oid = to_regclass('public.preferencias_acessibilidade');

SELECT grantee, privilege_type
FROM information_schema.role_table_grants
WHERE table_schema = 'public' AND table_name = 'preferencias_acessibilidade'
ORDER BY grantee, privilege_type;

SELECT grantee, column_name, privilege_type
FROM information_schema.role_column_grants
WHERE table_schema = 'public' AND table_name = 'preferencias_acessibilidade'
ORDER BY grantee, column_name, privilege_type;

SELECT policyname, roles, cmd, qual, with_check
FROM pg_policies
WHERE schemaname = 'public' AND tablename = 'preferencias_acessibilidade'
ORDER BY policyname;
