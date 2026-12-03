-- READ ONLY POSTFLIGHT. Run after manually applying the proposed remediation.
-- Reads catalogs only; it does not read application rows or change database state.

SELECT current_database() AS database_name,
       current_user AS effective_sql_editor_role,
       has_schema_privilege('anon', 'public', 'USAGE') AS anon_public_schema_usage,
       has_schema_privilege('authenticated', 'public', 'USAGE') AS authenticated_public_schema_usage;

WITH targets(table_name) AS (
    VALUES
      ('usuarios'), ('sessoes_usuario'), ('usuario_roles'), ('roles'), ('oscs'),
      ('osc_membros'), ('osc_ods'), ('osc_causas'), ('post'), ('post_causas'),
      ('preferencias_acessibilidade'), ('vagas_voluntariado'), ('candidaturas_voluntariado'),
      ('codigos_autenticacao'), ('doacao_stripe_events'), ('doacoes'), ('stripe_accounts')
)
SELECT 'public.' || t.table_name AS object_name,
       pg_get_userbyid(c.relowner) AS owner,
       c.relrowsecurity AS rls_enabled,
       c.relforcerowsecurity AS rls_forced,
       has_table_privilege('anon', c.oid, 'SELECT') AS anon_select,
       has_table_privilege('anon', c.oid, 'INSERT') AS anon_insert,
       has_table_privilege('anon', c.oid, 'UPDATE') AS anon_update,
       has_table_privilege('anon', c.oid, 'DELETE') AS anon_delete,
       has_table_privilege('authenticated', c.oid, 'SELECT') AS authenticated_select,
       has_table_privilege('authenticated', c.oid, 'INSERT') AS authenticated_insert,
       has_table_privilege('authenticated', c.oid, 'UPDATE') AS authenticated_update,
       has_table_privilege('authenticated', c.oid, 'DELETE') AS authenticated_delete,
       has_table_privilege(current_user, c.oid, 'SELECT') AS current_role_select
FROM targets t
JOIN pg_class c ON c.relnamespace = 'public'::regnamespace
               AND c.relname = t.table_name AND c.relkind IN ('r','p')
ORDER BY t.table_name;

SELECT n.nspname || '.' || c.relname AS sequence_name,
       has_sequence_privilege('anon', c.oid, 'USAGE') AS anon_usage,
       has_sequence_privilege('anon', c.oid, 'SELECT') AS anon_select,
       has_sequence_privilege('anon', c.oid, 'UPDATE') AS anon_update,
       has_sequence_privilege('authenticated', c.oid, 'USAGE') AS authenticated_usage,
       has_sequence_privilege('authenticated', c.oid, 'SELECT') AS authenticated_select,
       has_sequence_privilege('authenticated', c.oid, 'UPDATE') AS authenticated_update
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relkind = 'S'
ORDER BY c.relname;

SELECT pg_get_userbyid(d.defaclrole) AS object_creator,
       n.nspname AS schema_name,
       d.defaclobjtype AS object_type,
       CASE WHEN a.grantee = 0 THEN 'PUBLIC' ELSE grantee.rolname END AS grantee,
       a.privilege_type
FROM pg_default_acl d
JOIN pg_namespace n ON n.oid = d.defaclnamespace
CROSS JOIN LATERAL aclexplode(d.defaclacl) a
LEFT JOIN pg_roles grantee ON grantee.oid = a.grantee
WHERE pg_get_userbyid(d.defaclrole) = 'postgres'
  AND n.nspname = 'public'
  AND grantee.rolname IN ('anon','authenticated');

SELECT p.proname AS trigger_function,
       has_function_privilege('anon', p.oid, 'EXECUTE') AS anon_execute,
       has_function_privilege('authenticated', p.oid, 'EXECUTE') AS authenticated_execute,
       has_function_privilege(current_user, p.oid, 'EXECUTE') AS current_role_execute
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname = 'public'
  AND p.proname IN ('guard_support_conversation_identity', 'prevent_support_history_mutation')
ORDER BY p.proname;

SELECT r.rolname AS object_creator,
       EXISTS (
         SELECT 1
         FROM pg_default_acl d
         CROSS JOIN LATERAL aclexplode(COALESCE(d.defaclacl, acldefault('f'::"char", r.oid))) a
         WHERE d.defaclrole = r.oid AND d.defaclnamespace = 0 AND d.defaclobjtype = 'f'
           AND a.grantee = 0 AND a.privilege_type = 'EXECUTE'
       ) OR NOT EXISTS (
         SELECT 1 FROM pg_default_acl d
         WHERE d.defaclrole = r.oid AND d.defaclnamespace = 0 AND d.defaclobjtype = 'f'
       ) AS public_execute_is_implicit_for_new_functions
FROM pg_roles r
WHERE r.rolname = 'postgres';

-- Expected: all anon/authenticated privilege columns above are false for every target;
-- sequence privileges are false; owner access remains true; all 17 target tables have RLS on.
-- Expected: anon/authenticated cannot execute the trigger-only guards and new
-- postgres-created functions do not inherit PUBLIC EXECUTE.
-- No storage object ACL, policy, bucket, view, or GraphQL function was changed by the proposed script.
