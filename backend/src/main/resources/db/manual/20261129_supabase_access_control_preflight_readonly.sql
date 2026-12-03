-- READ ONLY PREFLIGHT. Run in Supabase SQL Editor before reviewing the proposed remediation.
-- Reads PostgreSQL catalogs only; it does not select application rows or change database state.

SELECT current_database() AS database_name,
       current_user AS effective_sql_editor_role,
       r.rolsuper AS role_is_superuser,
       r.rolbypassrls AS role_bypasses_rls,
       has_schema_privilege('anon', 'public', 'USAGE') AS anon_public_schema_usage,
       has_schema_privilege('authenticated', 'public', 'USAGE') AS authenticated_public_schema_usage
FROM pg_roles r
WHERE r.rolname = current_user;

-- A value appears only when PostgREST schemas were set at role/database level.
-- Supabase Dashboard API settings remain authoritative for project-wide exposure.
SELECT r.rolname AS role_name,
       d.datname AS database_name,
       split_part(cfg, '=', 1) AS setting_name,
       split_part(cfg, '=', 2) AS configured_schema_list
FROM pg_db_role_setting s
JOIN pg_roles r ON r.oid = s.setrole
LEFT JOIN pg_database d ON d.oid = s.setdatabase
CROSS JOIN LATERAL unnest(s.setconfig) AS cfg
WHERE r.rolname IN ('authenticator', 'anon', 'authenticated')
  AND cfg LIKE 'pgrst.db_schemas=%'
ORDER BY role_name, database_name;

WITH target_tables(table_name) AS (
    VALUES
      ('admin_assignments'), ('admin_auth_challenges'), ('admin_auth_controls'),
      ('admin_auth_deliveries'), ('admin_operation_audit_events'),
      ('admin_privileged_sessions'), ('admin_security_audit_events'),
      ('candidaturas_voluntariado'), ('codigos_autenticacao'),
      ('content_moderation_blocks'), ('content_report_review_history'), ('content_reports'),
      ('doacao_stripe_events'), ('doacoes'), ('donation_campaign_contributions'),
      ('donation_campaign_ledger_entries'), ('donation_campaign_moderation_history'),
      ('donation_campaign_quotes'), ('donation_campaign_stripe_events'), ('donation_campaigns'),
      ('donation_fee_rules'), ('historico_status_osc'), ('moderation_appeals'),
      ('moderation_point_ledger'), ('moderation_point_restrictions'),
      ('ngo_representative_verification_ai_job_events'), ('ngo_representative_verification_ai_jobs'),
      ('ngo_representative_verification_applications'),
      ('ngo_representative_verification_audit_metadata_redactions'),
      ('ngo_representative_verification_config'),
      ('ngo_representative_verification_disposal_metadata_redactions'),
      ('ngo_representative_verification_events'), ('ngo_representative_verification_evidence'),
      ('ngo_representative_verification_evidence_disposal_events'),
      ('ngo_representative_verification_legacy_exemptions'),
      ('ngo_representative_verification_retention_approval_events'),
      ('ngo_representative_verification_submissions'), ('noticias_sociais'),
      ('noticias_sociais_refresh_runs'), ('noticias_sociais_refresh_state'), ('osc_causas'),
      ('osc_membros'), ('osc_ods'), ('oscs'), ('phone_verification_challenges'), ('post'),
      ('post_causas'), ('preferencias_acessibilidade'), ('recuperacoes_senha'), ('roles'),
      ('sessoes_usuario'), ('sessoes_usuario_refresh_consumidos'), ('stripe_accounts'),
      ('support_conversation_events'), ('support_conversations'), ('support_messages'),
      ('support_retention_authorizations'), ('support_volunteer_application_drafts'),
      ('support_volunteer_application_receipts'), ('usuario_aceites'),
      ('usuario_causas_preferidas'), ('usuario_roles'), ('usuarios'), ('vagas_voluntariado')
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
       has_table_privilege('authenticated', c.oid, 'DELETE') AS authenticated_delete
FROM target_tables t
LEFT JOIN pg_class c ON c.relnamespace = 'public'::regnamespace
                    AND c.relname = t.table_name AND c.relkind IN ('r','p')
ORDER BY t.table_name;

SELECT n.nspname || '.' || c.relname AS sequence_name,
       pg_get_userbyid(c.relowner) AS owner,
       has_sequence_privilege('anon', c.oid, 'USAGE') AS anon_usage,
       has_sequence_privilege('anon', c.oid, 'SELECT') AS anon_select,
       has_sequence_privilege('anon', c.oid, 'UPDATE') AS anon_update,
       has_sequence_privilege('authenticated', c.oid, 'USAGE') AS authenticated_usage,
       has_sequence_privilege('authenticated', c.oid, 'SELECT') AS authenticated_select,
       has_sequence_privilege('authenticated', c.oid, 'UPDATE') AS authenticated_update
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relkind = 'S'
ORDER BY c.relname;

SELECT schemaname, tablename, policyname, roles, cmd, permissive, qual, with_check
FROM pg_policies
WHERE schemaname IN ('public', 'storage')
ORDER BY schemaname, tablename, policyname;

SELECT table_schema, table_name, column_name, grantee, privilege_type, is_grantable
FROM information_schema.column_privileges
WHERE table_schema IN ('public', 'storage')
  AND grantee IN ('PUBLIC', 'anon', 'authenticated')
ORDER BY table_schema, table_name, column_name, grantee, privilege_type;

SELECT n.nspname || '.' || p.proname || '(' || pg_get_function_identity_arguments(p.oid) || ')' AS function_name,
       pg_get_userbyid(p.proowner) AS owner,
       p.prosecdef AS security_definer,
       p.proconfig AS function_settings,
       has_function_privilege('anon', p.oid, 'EXECUTE') AS anon_execute,
       has_function_privilege('authenticated', p.oid, 'EXECUTE') AS authenticated_execute,
       has_function_privilege(current_user, p.oid, 'EXECUTE') AS current_role_execute
FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname IN ('public', 'storage', 'graphql_public')
ORDER BY n.nspname, p.proname, pg_get_function_identity_arguments(p.oid);

SELECT pg_get_userbyid(d.defaclrole) AS object_creator,
       COALESCE(n.nspname, '<all schemas>') AS schema_name,
       d.defaclobjtype AS object_type,
       CASE WHEN a.grantee = 0 THEN 'PUBLIC' ELSE grantee.rolname END AS grantee,
       a.privilege_type, a.is_grantable
FROM pg_default_acl d
LEFT JOIN pg_namespace n ON n.oid = d.defaclnamespace
CROSS JOIN LATERAL aclexplode(d.defaclacl) a
LEFT JOIN pg_roles grantee ON grantee.oid = a.grantee
WHERE (pg_get_userbyid(d.defaclrole) IN ('postgres', 'supabase_admin') AND n.nspname = 'public')
ORDER BY object_creator, schema_name, object_type, grantee, a.privilege_type;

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

-- PostgREST's exposed-schema list is project configuration and is not reliably visible
-- from an ordinary JDBC session. Confirm it in Supabase Dashboard > API settings.
