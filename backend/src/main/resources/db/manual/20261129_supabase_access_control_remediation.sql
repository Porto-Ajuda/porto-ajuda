-- PROPOSED REMEDIATION ONLY. Review and run manually after the read-only preflight.
-- Before execution, independently match the SQL Editor project's reference to the
-- confirmed development project. Both development and production can report database "postgres".
-- No data is read, changed, deleted, or recreated. Backend JDBC uses the existing
-- owner role and retains ownership privileges. Supabase Storage objects/policies are untouched.
-- The application frontend accesses data through the backend; it does not use PostgREST.

BEGIN;
SET LOCAL lock_timeout = '5s';

DO $$
DECLARE
    missing_count integer;
    wrong_owner_count integer;
    unexpected_rls_count integer;
BEGIN
    IF current_user <> 'postgres' THEN
        RAISE EXCEPTION 'Run only as the verified postgres object owner; no changes applied';
    END IF;

    SELECT count(*) INTO missing_count
    FROM (VALUES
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
    ) AS expected(table_name)
    LEFT JOIN pg_class c ON c.relnamespace = 'public'::regnamespace
                        AND c.relname = expected.table_name AND c.relkind IN ('r','p')
    WHERE c.oid IS NULL;
    IF missing_count <> 0 THEN
        RAISE EXCEPTION 'Expected public application tables changed; review preflight; no changes applied';
    END IF;

    SELECT count(*) INTO wrong_owner_count
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE n.nspname = 'public'
      AND c.relkind IN ('r','p','S')
      AND c.relname = ANY (ARRAY[
        'usuarios','sessoes_usuario','usuario_roles','roles','oscs','osc_membros','osc_ods',
        'osc_causas','post','post_causas','preferencias_acessibilidade','vagas_voluntariado',
        'candidaturas_voluntariado','codigos_autenticacao','doacao_stripe_events','doacoes','stripe_accounts'
      ])
      AND pg_get_userbyid(c.relowner) <> 'postgres';
    IF wrong_owner_count <> 0 THEN
        RAISE EXCEPTION 'A sensitive target is no longer owned by postgres; no changes applied';
    END IF;

    SELECT count(*) INTO unexpected_rls_count
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE n.nspname = 'public'
      AND c.relname = ANY (ARRAY[
        'usuarios','sessoes_usuario','usuario_roles','roles','oscs','osc_membros','osc_ods',
        'osc_causas','post','post_causas','preferencias_acessibilidade','vagas_voluntariado'
      ])
      AND c.relrowsecurity;
    IF unexpected_rls_count <> 0 THEN
        RAISE EXCEPTION 'The audited RLS-off target set changed; review preflight; no changes applied';
    END IF;
END $$;

-- Remove only the direct grants found in preflight. Owner and service_role grants remain.
REVOKE ALL PRIVILEGES ON TABLE
    public.usuarios, public.sessoes_usuario, public.usuario_roles, public.roles,
    public.oscs, public.osc_membros, public.osc_ods, public.osc_causas,
    public.post, public.post_causas, public.preferencias_acessibilidade, public.vagas_voluntariado,
    public.candidaturas_voluntariado, public.codigos_autenticacao, public.doacao_stripe_events,
    public.doacoes, public.stripe_accounts
FROM anon, authenticated;

-- Defense in depth for the 12 app tables that were RLS-off. There are no direct
-- Supabase client policies; current backend JDBC role has BYPASSRLS and retains access.
ALTER TABLE public.usuarios ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sessoes_usuario ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.usuario_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.oscs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.osc_membros ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.osc_ods ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.osc_causas ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_causas ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.preferencias_acessibilidade ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.vagas_voluntariado ENABLE ROW LEVEL SECURITY;

REVOKE ALL PRIVILEGES ON SEQUENCE
    public.candidaturas_voluntariado_id_seq, public.codigos_autenticacao_id_seq,
    public.content_moderation_blocks_id_seq, public.content_report_review_history_id_seq,
    public.content_reports_id_seq, public.doacoes_id_seq, public.donation_campaign_contributions_id_seq,
    public.donation_campaign_ledger_entries_id_seq, public.donation_campaign_moderation_history_id_seq,
    public.donation_campaigns_id_seq, public.historico_status_osc_id_seq, public.moderation_appeals_id_seq,
    public.moderation_point_ledger_id_seq, public.moderation_point_restrictions_id_seq,
    public.ngo_representative_verification_ai_job_events_id_seq,
    public.ngo_representative_verification_ai_jobs_id_seq,
    public.ngo_representative_verification_applications_id_seq,
    public.ngo_representative_verification_audit_metadata_redaction_id_seq,
    public.ngo_representative_verification_disposal_metadata_redact_id_seq,
    public.ngo_representative_verification_events_id_seq,
    public.ngo_representative_verification_evidence_disposal_events_id_seq,
    public.ngo_representative_verification_evidence_id_seq,
    public.ngo_representative_verification_retention_approval_event_id_seq,
    public.ngo_representative_verification_submissions_id_seq, public.noticias_sociais_id_seq,
    public.oscs_id_seq, public.post_id_seq, public.preferencias_acessibilidade_id_seq,
    public.recuperacoes_senha_id_seq, public.roles_id_seq, public.sessoes_usuario_id_seq,
    public.sessoes_usuario_refresh_consumidos_id_seq, public.stripe_accounts_id_seq,
    public.support_conversation_events_id_seq, public.support_messages_id_seq,
    public.usuario_aceites_id_seq, public.usuarios_id_seq, public.vagas_voluntariado_id_seq
FROM anon, authenticated;

-- These two SECURITY DEFINER routines are trigger-only (RETURNS trigger), not RPC
-- handlers. Remove leftover direct EXECUTE grants while preserving trigger behavior.
REVOKE EXECUTE ON FUNCTION public.guard_support_conversation_identity() FROM anon, authenticated;
REVOKE EXECUTE ON FUNCTION public.prevent_support_history_mutation() FROM anon, authenticated;

-- Prevent the same explicit anon/authenticated grants from being re-created by future
-- public objects owned by the application's verified postgres migration role.
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL PRIVILEGES ON TABLES FROM anon, authenticated;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE ALL PRIVILEGES ON SEQUENCES FROM anon, authenticated;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    REVOKE EXECUTE ON FUNCTIONS FROM anon, authenticated;
-- PostgreSQL grants EXECUTE on new functions to PUBLIC by default. Remove that
-- global default for functions created by the application migration role; grant
-- EXECUTE explicitly to a narrowly chosen role when a future function requires it.
ALTER DEFAULT PRIVILEGES FOR ROLE postgres
    REVOKE EXECUTE ON FUNCTIONS FROM PUBLIC;

-- Review the postflight output in a separate read-only script, then commit this transaction.
-- If any statement or verification fails, issue ROLLBACK instead of COMMIT.
COMMIT;
