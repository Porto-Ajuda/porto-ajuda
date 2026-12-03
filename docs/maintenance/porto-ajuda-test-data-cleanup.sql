-- Porto Ajuda source inventory/preflight only.
-- This file intentionally contains SELECT statements only; it does not mutate any database.
-- Source database was observed as PostgreSQL 17.11. Run only with a read-only DB role when possible.
-- The backup archive is not fully restore-verified; do not use this file as authorization to clean.

BEGIN TRANSACTION READ ONLY;
SET LOCAL statement_timeout = '60s';

SELECT current_database() AS database_name,
       current_setting('server_version') AS server_version,
       current_setting('transaction_read_only') AS transaction_read_only;

-- Identity rows needed for the reviewed preserve set.
SELECT id, nome, cnpj
  FROM public.oscs
 WHERE id IN (10,11)
 ORDER BY id;

-- Aggregate user/auth counts only; never select user credentials or identifiers.
SELECT (SELECT count(*) FROM public.usuarios) AS public_user_rows,
       (SELECT count(*) FROM auth.users) AS supabase_auth_user_rows,
       (SELECT count(*) FROM public.roles) AS role_rows,
       (SELECT count(*) FROM public.usuario_roles) AS user_role_rows,
       (SELECT count(*) FROM public.sessoes_usuario) AS user_session_rows;

-- Exact table totals to refresh the previously reviewed row-count baseline.
SELECT table_name, row_count
  FROM (
    SELECT 'admin_assignments'::text table_name, count(*)::bigint row_count FROM public.admin_assignments
    UNION ALL SELECT 'admin_auth_challenges', count(*) FROM public.admin_auth_challenges
    UNION ALL SELECT 'admin_auth_controls', count(*) FROM public.admin_auth_controls
    UNION ALL SELECT 'admin_auth_deliveries', count(*) FROM public.admin_auth_deliveries
    UNION ALL SELECT 'admin_operation_audit_events', count(*) FROM public.admin_operation_audit_events
    UNION ALL SELECT 'admin_privileged_sessions', count(*) FROM public.admin_privileged_sessions
    UNION ALL SELECT 'admin_security_audit_events', count(*) FROM public.admin_security_audit_events
    UNION ALL SELECT 'candidaturas_voluntariado', count(*) FROM public.candidaturas_voluntariado
    UNION ALL SELECT 'codigos_autenticacao', count(*) FROM public.codigos_autenticacao
    UNION ALL SELECT 'content_moderation_blocks', count(*) FROM public.content_moderation_blocks
    UNION ALL SELECT 'content_report_review_history', count(*) FROM public.content_report_review_history
    UNION ALL SELECT 'content_reports', count(*) FROM public.content_reports
    UNION ALL SELECT 'doacao_stripe_events', count(*) FROM public.doacao_stripe_events
    UNION ALL SELECT 'doacoes', count(*) FROM public.doacoes
    UNION ALL SELECT 'donation_campaign_contributions', count(*) FROM public.donation_campaign_contributions
    UNION ALL SELECT 'donation_campaign_ledger_entries', count(*) FROM public.donation_campaign_ledger_entries
    UNION ALL SELECT 'donation_campaign_moderation_history', count(*) FROM public.donation_campaign_moderation_history
    UNION ALL SELECT 'donation_campaign_quotes', count(*) FROM public.donation_campaign_quotes
    UNION ALL SELECT 'donation_campaign_stripe_events', count(*) FROM public.donation_campaign_stripe_events
    UNION ALL SELECT 'donation_campaigns', count(*) FROM public.donation_campaigns
    UNION ALL SELECT 'donation_fee_rules', count(*) FROM public.donation_fee_rules
    UNION ALL SELECT 'historico_status_osc', count(*) FROM public.historico_status_osc
    UNION ALL SELECT 'moderation_appeals', count(*) FROM public.moderation_appeals
    UNION ALL SELECT 'moderation_point_ledger', count(*) FROM public.moderation_point_ledger
    UNION ALL SELECT 'moderation_point_restrictions', count(*) FROM public.moderation_point_restrictions
    UNION ALL SELECT 'ngo_representative_verification_ai_job_events', count(*) FROM public.ngo_representative_verification_ai_job_events
    UNION ALL SELECT 'ngo_representative_verification_ai_jobs', count(*) FROM public.ngo_representative_verification_ai_jobs
    UNION ALL SELECT 'ngo_representative_verification_applications', count(*) FROM public.ngo_representative_verification_applications
    UNION ALL SELECT 'ngo_representative_verification_audit_metadata_redactions', count(*) FROM public.ngo_representative_verification_audit_metadata_redactions
    UNION ALL SELECT 'ngo_representative_verification_config', count(*) FROM public.ngo_representative_verification_config
    UNION ALL SELECT 'ngo_representative_verification_disposal_metadata_redactions', count(*) FROM public.ngo_representative_verification_disposal_metadata_redactions
    UNION ALL SELECT 'ngo_representative_verification_evidence_disposal_events', count(*) FROM public.ngo_representative_verification_evidence_disposal_events
    UNION ALL SELECT 'ngo_representative_verification_legacy_exemptions', count(*) FROM public.ngo_representative_verification_legacy_exemptions
    UNION ALL SELECT 'ngo_representative_verification_retention_approval_events', count(*) FROM public.ngo_representative_verification_retention_approval_events
    UNION ALL SELECT 'ngo_representative_verification_events', count(*) FROM public.ngo_representative_verification_events
    UNION ALL SELECT 'ngo_representative_verification_evidence', count(*) FROM public.ngo_representative_verification_evidence
    UNION ALL SELECT 'ngo_representative_verification_submissions', count(*) FROM public.ngo_representative_verification_submissions
    UNION ALL SELECT 'osc_causas', count(*) FROM public.osc_causas
    UNION ALL SELECT 'osc_membros', count(*) FROM public.osc_membros
    UNION ALL SELECT 'osc_ods', count(*) FROM public.osc_ods
    UNION ALL SELECT 'oscs', count(*) FROM public.oscs
    UNION ALL SELECT 'phone_verification_challenges', count(*) FROM public.phone_verification_challenges
    UNION ALL SELECT 'post', count(*) FROM public.post
    UNION ALL SELECT 'post_causas', count(*) FROM public.post_causas
    UNION ALL SELECT 'preferencias_acessibilidade', count(*) FROM public.preferencias_acessibilidade
    UNION ALL SELECT 'recuperacoes_senha', count(*) FROM public.recuperacoes_senha
    UNION ALL SELECT 'roles', count(*) FROM public.roles
    UNION ALL SELECT 'sessoes_usuario', count(*) FROM public.sessoes_usuario
    UNION ALL SELECT 'stripe_accounts', count(*) FROM public.stripe_accounts
    UNION ALL SELECT 'support_conversation_events', count(*) FROM public.support_conversation_events
    UNION ALL SELECT 'support_conversations', count(*) FROM public.support_conversations
    UNION ALL SELECT 'support_messages', count(*) FROM public.support_messages
    UNION ALL SELECT 'support_retention_authorizations', count(*) FROM public.support_retention_authorizations
    UNION ALL SELECT 'support_volunteer_application_drafts', count(*) FROM public.support_volunteer_application_drafts
    UNION ALL SELECT 'support_volunteer_application_receipts', count(*) FROM public.support_volunteer_application_receipts
    UNION ALL SELECT 'usuario_roles', count(*) FROM public.usuario_roles
    UNION ALL SELECT 'usuarios', count(*) FROM public.usuarios
    UNION ALL SELECT 'vagas_voluntariado', count(*) FROM public.vagas_voluntariado
  ) AS table_totals
 ORDER BY table_name;

-- Aggregate financial classification only; do not return transaction IDs, amounts, or donor data.
SELECT status, stripe_livemode, count(*) AS records,
       count(*) FILTER (WHERE stripe_session_id IS NOT NULL) AS session_linked,
       count(*) FILTER (WHERE stripe_payment_intent_id IS NOT NULL) AS payment_intent_linked
  FROM public.doacoes
 GROUP BY status, stripe_livemode
 ORDER BY status, stripe_livemode;

SELECT event_type, count(*) AS event_rows
  FROM public.doacao_stripe_events
 GROUP BY event_type
 ORDER BY event_type;

SELECT livemode,
       count(*) AS account_mapping_rows,
       count(*) FILTER (WHERE id_osc IN (10,11)) AS protected_ngo_mappings,
       count(*) FILTER (WHERE id_osc NOT IN (10,11)) AS other_ngo_mappings
  FROM public.stripe_accounts
 GROUP BY livemode
 ORDER BY livemode;

-- Full visible foreign-key graph outside PostgreSQL system schemas.
SELECT child_ns.nspname AS child_schema,
       child.relname AS child_table,
       string_agg(child_attr.attname, ',' ORDER BY child_key.ord) AS child_columns,
       parent_ns.nspname AS parent_schema,
       parent.relname AS parent_table,
       string_agg(parent_attr.attname, ',' ORDER BY parent_key.ord) AS parent_columns,
       CASE con.confdeltype
         WHEN 'a' THEN 'NO ACTION'
         WHEN 'r' THEN 'RESTRICT'
         WHEN 'c' THEN 'CASCADE'
         WHEN 'n' THEN 'SET NULL'
         WHEN 'd' THEN 'SET DEFAULT'
       END AS on_delete,
       con.conname AS constraint_name
  FROM pg_constraint con
  JOIN pg_class child ON child.oid=con.conrelid
  JOIN pg_namespace child_ns ON child_ns.oid=child.relnamespace
  JOIN pg_class parent ON parent.oid=con.confrelid
  JOIN pg_namespace parent_ns ON parent_ns.oid=parent.relnamespace
  CROSS JOIN LATERAL unnest(con.conkey) WITH ORDINALITY child_key(attnum,ord)
  JOIN LATERAL unnest(con.confkey) WITH ORDINALITY parent_key(attnum,ord)
    ON parent_key.ord=child_key.ord
  JOIN pg_attribute child_attr ON child_attr.attrelid=child.oid AND child_attr.attnum=child_key.attnum
  JOIN pg_attribute parent_attr ON parent_attr.attrelid=parent.oid AND parent_attr.attnum=parent_key.attnum
 WHERE con.contype='f'
   AND child_ns.nspname NOT IN ('pg_catalog','information_schema')
 GROUP BY child_ns.nspname,child.relname,parent_ns.nspname,parent.relname,
          con.confdeltype,con.conname
 ORDER BY parent_ns.nspname,parent.relname,child_ns.nspname,child.relname,con.conname;

-- Aggregate object counts only. Storage bytes/objects are never changed by this script.
SELECT bucket_id, count(*) AS object_rows
  FROM storage.objects
 GROUP BY bucket_id
 ORDER BY bucket_id;

ROLLBACK;
