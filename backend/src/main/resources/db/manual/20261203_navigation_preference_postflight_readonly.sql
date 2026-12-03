-- Read-only postflight. Confirms column type/default/nullability and value constraint.
SELECT table_schema, table_name, column_name, data_type, character_maximum_length,
       is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name = 'preferencias_acessibilidade'
  AND column_name = 'aplicativo_navegacao';

SELECT conname, convalidated, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE conrelid = to_regclass('public.preferencias_acessibilidade')
  AND conname = 'ck_preferencias_acessibilidade_aplicativo_navegacao';

SELECT grantee, privilege_type
FROM information_schema.role_table_grants
WHERE table_schema = 'public' AND table_name = 'preferencias_acessibilidade'
ORDER BY grantee, privilege_type;

SELECT grantee, column_name, privilege_type
FROM information_schema.role_column_grants
WHERE table_schema = 'public' AND table_name = 'preferencias_acessibilidade'
  AND column_name = 'aplicativo_navegacao'
ORDER BY grantee, privilege_type;

SELECT policyname, roles, cmd, qual, with_check
FROM pg_policies
WHERE schemaname = 'public' AND tablename = 'preferencias_acessibilidade'
ORDER BY policyname;
