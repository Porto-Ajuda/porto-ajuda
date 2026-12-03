-- Read-only checks for the new clean staging database after selective import.
-- This validates aggregate counts/references only; no personal fields or credentials are selected.
BEGIN TRANSACTION READ ONLY;
SET LOCAL statement_timeout='60s';

DO $scope_assertions$
BEGIN
    IF (SELECT count(*) FROM public.usuarios)<>6
       OR (SELECT count(*) FROM public.usuarios WHERE id>60)<>0
       OR (SELECT array_agg(id ORDER BY id) FROM public.usuarios)<>ARRAY[47,48,50,51,52,53]
       OR (SELECT count(*) FROM public.usuarios WHERE senha_hash IS NOT NULL)<>6 THEN
        RAISE EXCEPTION 'Validation failed: user scope/hash-presence differs from approved cutoff.';
    END IF;
    IF (SELECT count(*) FROM public.oscs)<>2
       OR (SELECT count(*) FROM public.oscs WHERE id IN (10,11))<>2
       OR (SELECT count(*) FROM public.oscs WHERE id=10 AND cnpj='58218207000117')<>1
       OR (SELECT count(*) FROM public.oscs WHERE id=11 AND cnpj='55674980000108')<>1
       OR EXISTS (SELECT 1 FROM public.oscs WHERE id NOT IN (10,11)) THEN
        RAISE EXCEPTION 'Validation failed: staging must contain exactly NGOs 10 and 11.';
    END IF;
    IF (SELECT count(*) FROM public.osc_membros WHERE id_osc IN (10,11))<>3
       OR (SELECT count(*) FROM public.osc_membros WHERE id_osc IN (10,11) AND cargo_osc='CRIADOR')<>2
       OR (SELECT count(*) FROM public.osc_membros WHERE id_osc IN (10,11) AND cargo_osc='ADMINISTRADOR')<>1
       OR (SELECT count(*) FROM public.osc_membros WHERE (id_osc,id_usuario,cargo_osc) IN ((10,47,'CRIADOR'),(11,47,'CRIADOR'),(11,51,'ADMINISTRADOR')))<>3
       OR EXISTS (SELECT 1 FROM public.osc_membros WHERE id_osc IN (10,11) AND id_usuario>60)
       OR EXISTS (SELECT 1 FROM public.oscs o LEFT JOIN public.usuarios u ON u.id=o.id_usuario_criador WHERE o.id IN (10,11) AND (u.id IS NULL OR o.id_usuario_criador<>47)) THEN
        RAISE EXCEPTION 'Validation failed: protected NGO owner/membership relationship is invalid.';
    END IF;
    IF (SELECT count(*) FROM public.roles)<>3
       OR (SELECT array_agg(id ORDER BY id) FROM public.roles)<>ARRAY[1,2,3]
       OR (SELECT count(*) FROM public.usuario_roles)<>13
       OR EXISTS (SELECT 1 FROM public.usuario_roles ur LEFT JOIN public.usuarios u ON u.id=ur.id_usuario LEFT JOIN public.roles r ON r.id=ur.id_role WHERE u.id IS NULL OR r.id IS NULL OR ur.id_usuario>60)
       OR (SELECT count(*) FROM public.preferencias_acessibilidade)<>3 THEN
        RAISE EXCEPTION 'Validation failed: user roles/preferences are missing or outside the approved scope.';
    END IF;
    IF (SELECT count(*) FROM public.admin_assignments WHERE status='ACTIVE')<>2
       OR (SELECT array_agg(usuario_id ORDER BY usuario_id) FROM public.admin_assignments WHERE status='ACTIVE')<>ARRAY[47,48]
       OR (SELECT count(*) FROM public.admin_assignments WHERE status='ACTIVE' AND profile='SUPER_ADMIN')<>2
       OR EXISTS (SELECT 1 FROM public.admin_assignments a LEFT JOIN public.usuarios u ON u.id=a.usuario_id WHERE a.status='ACTIVE' AND (u.id IS NULL OR a.usuario_id>60)) THEN
        RAISE EXCEPTION 'Validation failed: active platform administrator assignments are invalid.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM (VALUES
            ('usuarios_id_seq',53::bigint),
            ('roles_id_seq',3::bigint),
            ('oscs_id_seq',11::bigint)
        ) expected(sequence_name,last_value)
        LEFT JOIN pg_sequences s ON s.schemaname='public' AND s.sequencename=expected.sequence_name
        WHERE s.last_value IS DISTINCT FROM expected.last_value
    ) THEN
        RAISE EXCEPTION 'Validation failed: sequence positions do not match imported maximum IDs.';
    END IF;
    IF EXISTS (SELECT 1 FROM public.post)
       OR EXISTS (SELECT 1 FROM public.candidaturas_voluntariado)
       OR EXISTS (SELECT 1 FROM public.content_reports)
       OR EXISTS (SELECT 1 FROM public.moderation_point_ledger)
       OR EXISTS (SELECT 1 FROM public.moderation_appeals)
       OR EXISTS (SELECT 1 FROM public.donation_campaigns) THEN
        RAISE EXCEPTION 'Validation failed: excluded content/moderation/campaign rows exist.';
    END IF;
END
$scope_assertions$;

SELECT current_database() AS database_name,
       current_setting('server_version') AS server_version,
       current_setting('transaction_read_only') AS transaction_read_only;

SELECT (SELECT count(*) FROM public.usuarios) AS application_users,
       (SELECT count(*) FROM public.usuarios WHERE id<=60) AS retained_users_id_le_60,
       (SELECT count(*) FROM public.usuarios WHERE id>60) AS forbidden_users_id_gt_60,
       (SELECT array_agg(id ORDER BY id) FROM public.usuarios) AS imported_user_ids,
       (SELECT count(*) FROM public.usuarios WHERE senha_hash IS NOT NULL) AS users_with_password_hash,
       (SELECT count(*) FROM auth.users) AS supabase_auth_users,
       (SELECT count(*) FROM public.oscs) AS ngo_rows,
       (SELECT count(*) FROM public.oscs WHERE id NOT IN (10,11)) AS non_preserved_ngo_rows,
       (SELECT count(*) FROM public.roles) AS role_rows,
       (SELECT count(*) FROM public.usuario_roles) AS user_role_links,
       (SELECT count(*) FROM public.preferencias_acessibilidade) AS preference_rows;

-- Expected baseline: 6 users (IDs 47,48,50,51,52,53), 0 IDs >60,
-- 3 roles, 13 retained role links, 3 preferences, 2 active admin assignments.

SELECT id, nome, cnpj
  FROM public.oscs
 WHERE id IN (10,11)
 ORDER BY id;

SELECT count(*) AS protected_ngo_rows,
       count(*) FILTER(WHERE o.id_usuario_criador IS NOT NULL AND u.id IS NOT NULL) AS valid_owner_links,
       count(*) FILTER(WHERE o.id_usuario_criador IS NULL OR u.id IS NULL OR o.id_usuario_criador>60) AS missing_or_out_of_scope_owner_links
  FROM public.oscs o
  LEFT JOIN public.usuarios u ON u.id=o.id_usuario_criador
 WHERE o.id IN (10,11);

SELECT count(*) AS protected_memberships,
       count(*) FILTER(WHERE m.cargo_osc='CRIADOR') AS creator_memberships,
       count(*) FILTER(WHERE m.cargo_osc='ADMINISTRADOR') AS administrator_memberships,
       count(*) FILTER(WHERE m.cargo_osc IN ('EDITOR','MEMBRO')) AS other_memberships,
       count(*) FILTER(WHERE m.id_usuario>60 OR u.id IS NULL) AS missing_or_out_of_scope_users
  FROM public.osc_membros m
  LEFT JOIN public.usuarios u ON u.id=m.id_usuario
 WHERE m.id_osc IN (10,11);

SELECT count(*) FILTER(WHERE a.status='ACTIVE') AS active_admin_assignments,
       count(*) FILTER(WHERE a.status='REVOKED') AS revoked_admin_assignments,
       count(*) FILTER(WHERE a.status='ACTIVE' AND (a.usuario_id>60 OR u.id IS NULL)) AS invalid_active_admin_users
  FROM public.admin_assignments a
  LEFT JOIN public.usuarios u ON u.id=a.usuario_id;

SELECT schemaname,sequencename,last_value
  FROM pg_sequences
 WHERE schemaname='public'
   AND sequencename IN ('usuarios_id_seq','roles_id_seq','oscs_id_seq')
 ORDER BY sequencename;

SELECT nome, count(*) AS role_rows
  FROM public.roles
 GROUP BY nome
 ORDER BY nome;

SELECT count(*) AS retained_user_role_links,
       count(*) FILTER (WHERE ur.id_usuario>60 OR u.id IS NULL OR r.id IS NULL) AS invalid_or_out_of_scope_links
  FROM public.usuario_roles ur
  LEFT JOIN public.usuarios u ON u.id=ur.id_usuario
  LEFT JOIN public.roles r ON r.id=ur.id_role;

SELECT count(*) FILTER(WHERE id_osc IN (10,11)) AS protected_memberships,
       count(*) FILTER(WHERE id_osc NOT IN (10,11)) AS non_preserved_memberships
  FROM public.osc_membros;
SELECT count(*) FILTER(WHERE id_osc IN (10,11)) AS protected_cause_links,
       count(*) FILTER(WHERE id_osc NOT IN (10,11)) AS non_preserved_cause_links
  FROM public.osc_causas;

-- All of these should be zero in the clean application database.
SELECT 'posts' AS data_set,count(*) FROM public.post
UNION ALL SELECT 'volunteer_opportunities',count(*) FROM public.vagas_voluntariado
UNION ALL SELECT 'volunteer_applications',count(*) FROM public.candidaturas_voluntariado
UNION ALL SELECT 'reports',count(*) FROM public.content_reports
UNION ALL SELECT 'report_review_history',count(*) FROM public.content_report_review_history
UNION ALL SELECT 'moderation_blocks',count(*) FROM public.content_moderation_blocks
UNION ALL SELECT 'moderation_point_ledger',count(*) FROM public.moderation_point_ledger
UNION ALL SELECT 'moderation_appeals',count(*) FROM public.moderation_appeals
UNION ALL SELECT 'moderation_restrictions',count(*) FROM public.moderation_point_restrictions
UNION ALL SELECT 'post_causes',count(*) FROM public.post_causas
UNION ALL SELECT 'ngo_verification_applications',count(*) FROM public.ngo_representative_verification_applications
UNION ALL SELECT 'ngo_verification_submissions',count(*) FROM public.ngo_representative_verification_submissions
UNION ALL SELECT 'ngo_verification_evidence',count(*) FROM public.ngo_representative_verification_evidence
UNION ALL SELECT 'ngo_verification_events',count(*) FROM public.ngo_representative_verification_events
UNION ALL SELECT 'ngo_verification_ai_jobs',count(*) FROM public.ngo_representative_verification_ai_jobs
UNION ALL SELECT 'ngo_verification_ai_job_events',count(*) FROM public.ngo_representative_verification_ai_job_events
UNION ALL SELECT 'support_conversations',count(*) FROM public.support_conversations
UNION ALL SELECT 'support_messages',count(*) FROM public.support_messages
UNION ALL SELECT 'support_events',count(*) FROM public.support_conversation_events
UNION ALL SELECT 'admin_operation_audit',count(*) FROM public.admin_operation_audit_events
UNION ALL SELECT 'admin_security_audit',count(*) FROM public.admin_security_audit_events
UNION ALL SELECT 'campaigns',count(*) FROM public.donation_campaigns
UNION ALL SELECT 'campaign_contributions',count(*) FROM public.donation_campaign_contributions
UNION ALL SELECT 'campaign_ledger_entries',count(*) FROM public.donation_campaign_ledger_entries
UNION ALL SELECT 'campaign_quotes',count(*) FROM public.donation_campaign_quotes
UNION ALL SELECT 'campaign_moderation_history',count(*) FROM public.donation_campaign_moderation_history
UNION ALL SELECT 'campaign_stripe_events',count(*) FROM public.donation_campaign_stripe_events
UNION ALL SELECT 'donations',count(*) FROM public.doacoes
UNION ALL SELECT 'donation_stripe_events',count(*) FROM public.doacao_stripe_events
UNION ALL SELECT 'stripe_account_mappings',count(*) FROM public.stripe_accounts
UNION ALL SELECT 'ngo_status_history',count(*) FROM public.historico_status_osc
UNION ALL SELECT 'user_sessions',count(*) FROM public.sessoes_usuario
UNION ALL SELECT 'temporary_auth_codes',count(*) FROM public.codigos_autenticacao
UNION ALL SELECT 'password_recovery_tokens',count(*) FROM public.recuperacoes_senha
UNION ALL SELECT 'phone_challenges',count(*) FROM public.phone_verification_challenges
UNION ALL SELECT 'admin_sessions',count(*) FROM public.admin_privileged_sessions
UNION ALL SELECT 'admin_auth_challenges',count(*) FROM public.admin_auth_challenges
UNION ALL SELECT 'admin_auth_deliveries',count(*) FROM public.admin_auth_deliveries
UNION ALL SELECT 'admin_auth_controls',count(*) FROM public.admin_auth_controls
UNION ALL SELECT 'donation_fee_rules',count(*) FROM public.donation_fee_rules
UNION ALL SELECT 'retracted_admin_assignments',count(*) FROM public.admin_assignments WHERE status='REVOKED'
ORDER BY 1;

-- System and preserved-registration configuration.
SELECT (SELECT count(*) FROM public.ngo_representative_verification_config) AS verification_config_rows,
       (SELECT count(*) FROM public.ngo_representative_verification_legacy_exemptions WHERE osc_id IN (10,11)) AS protected_ngo_legacy_exemptions,
       (SELECT count(*) FROM public.ngo_representative_verification_legacy_exemptions WHERE osc_id NOT IN (10,11)) AS other_ngo_legacy_exemptions,
       (SELECT count(*) FROM public.osc_causas WHERE id_osc IN (10,11)) AS protected_cause_links,
       (SELECT count(*) FROM public.osc_causas WHERE id_osc NOT IN (10,11)) AS other_cause_links,
       (SELECT count(*) FROM public.osc_ods WHERE id_osc IN (10,11)) AS protected_ods_links,
       (SELECT count(*) FROM public.osc_ods WHERE id_osc NOT IN (10,11)) AS other_ods_links;

-- No test-only fee rule should be imported. A production rule is a separate reviewed dependency.
SELECT count(*) FILTER(WHERE enabled AND test_only) AS enabled_test_fee_rules,
       count(*) FILTER(WHERE enabled AND NOT test_only) AS enabled_non_test_fee_rules,
       count(*) AS fee_rule_rows
  FROM public.donation_fee_rules;

-- Extension versions must be compared with the source project before cutover.
SELECT extname,extversion
  FROM pg_extension
 WHERE extname IN ('pg_stat_statements','pgcrypto','plpgsql','supabase_vault','uuid-ossp')
 ORDER BY extname;

SELECT n.nspname AS schema_name,
       count(*) FILTER(WHERE c.relkind IN ('r','p')) AS table_count,
       count(*) FILTER(WHERE c.relkind IN ('r','p') AND c.relrowsecurity) AS rls_tables,
       count(*) FILTER(WHERE c.relkind IN ('r','p') AND c.relforcerowsecurity) AS forced_rls_tables
  FROM pg_class c
  JOIN pg_namespace n ON n.oid=c.relnamespace
 WHERE n.nspname IN ('public','auth','storage','realtime','vault')
 GROUP BY n.nspname
 ORDER BY n.nspname;

SELECT schemaname,count(*) AS policy_count
  FROM pg_policies
 WHERE schemaname IN ('public','auth','storage','realtime','vault')
 GROUP BY schemaname
 ORDER BY schemaname;

SELECT count(*) AS public_function_count
  FROM pg_proc p
  JOIN pg_namespace n ON n.oid=p.pronamespace
  JOIN pg_language l ON l.oid=p.prolang
 WHERE n.nspname='public' AND l.lanname<>'internal';

SELECT to_regprocedure('public.validate_content_report_target()') IS NOT NULL AS report_target_guard,
       to_regprocedure('public.prevent_reported_content_delete()') IS NOT NULL AS reported_content_guard,
       to_regprocedure('public.guard_moderation_point_ledger()') IS NOT NULL AS points_ledger_guard,
       to_regprocedure('public.guard_moderation_appeal()') IS NOT NULL AS appeal_guard,
       to_regprocedure('public.guard_ngo_representative_verification_config_update()') IS NOT NULL AS verification_config_guard,
       to_regprocedure('public.guard_support_conversation_identity()') IS NOT NULL AS support_conversation_guard;

SELECT count(*) AS required_supabase_database_roles
  FROM pg_roles
 WHERE rolname IN ('anon','authenticated','authenticator','service_role','postgres',
                   'supabase_admin','supabase_auth_admin','supabase_storage_admin',
                   'supabase_realtime_admin','supabase_replication_admin',
                   'supabase_read_only_user','pgbouncer');

SELECT n.nspname AS schema_name,count(*) AS non_internal_trigger_count
  FROM pg_trigger t
  JOIN pg_class c ON c.oid=t.tgrelid
  JOIN pg_namespace n ON n.oid=c.relnamespace
 WHERE NOT t.tgisinternal
   AND n.nspname IN ('public','auth','storage','realtime','vault')
 GROUP BY n.nspname
 ORDER BY n.nspname;

SELECT count(*) AS orphan_user_role_links
  FROM public.usuario_roles ur
  LEFT JOIN public.usuarios u ON u.id=ur.id_usuario
  LEFT JOIN public.roles r ON r.id=ur.id_role
 WHERE u.id IS NULL OR r.id IS NULL;

SELECT count(*) AS orphan_ngo_memberships
  FROM public.osc_membros m
  LEFT JOIN public.oscs o ON o.id=m.id_osc
  LEFT JOIN public.usuarios u ON u.id=m.id_usuario
 WHERE o.id IS NULL OR u.id IS NULL;

-- Object URLs are preserved in row exports. A value of 6 here means the target Storage
-- project contains the six referenced profile/NGO image objects; 0 requires a separate decision.
WITH refs AS (
    SELECT o.logo AS url FROM public.oscs o WHERE o.id IN (10,11) AND o.logo IS NOT NULL
    UNION ALL
    SELECT u.foto_perfil_url FROM public.usuarios u WHERE u.foto_perfil_url IS NOT NULL
), parsed AS (
    SELECT substring(url from '/storage/v1/object/public/([^/]+)/') AS bucket_id,
           regexp_replace(url,'^.*/storage/v1/object/public/[^/]+/','') AS object_name
      FROM refs
     WHERE url ~ '/storage/v1/object/public/'
)
SELECT count(*) AS storage_url_rows,
       count(DISTINCT o.id) AS referenced_objects_present_in_target_storage
  FROM parsed p
  LEFT JOIN storage.objects o ON o.bucket_id=p.bucket_id AND o.name=p.object_name;

ROLLBACK;
