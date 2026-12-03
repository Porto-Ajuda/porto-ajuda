-- TARGETED ROLLBACK ONLY. Run manually if the remediation causes a reviewed regression.
-- Confirm the intended project reference in Supabase Dashboard before execution.
-- Restores the preflight-confirmed ALL grants on only the 17 affected tables and
-- all public sequences, plus the prior postgres-created-object defaults.
-- Does not change rows, ownership, RLS, policies, storage, or unrelated objects.

BEGIN;
SET LOCAL lock_timeout = '5s';

DO $$
BEGIN
    IF current_user <> 'postgres' THEN
        RAISE EXCEPTION 'Run only as the verified postgres object owner; no changes applied';
    END IF;
    IF EXISTS (
        SELECT 1 FROM pg_policies
        WHERE schemaname = 'public'
          AND tablename = ANY (ARRAY[
            'usuarios','sessoes_usuario','usuario_roles','roles','oscs','osc_membros','osc_ods',
            'osc_causas','post','post_causas','preferencias_acessibilidade','vagas_voluntariado'
          ])
    ) THEN
        RAISE EXCEPTION 'A policy now exists on a rollback target; review before rollback';
    END IF;
END $$;

GRANT ALL PRIVILEGES ON TABLE
    public.usuarios, public.sessoes_usuario, public.usuario_roles, public.roles,
    public.oscs, public.osc_membros, public.osc_ods, public.osc_causas,
    public.post, public.post_causas, public.preferencias_acessibilidade, public.vagas_voluntariado,
    public.candidaturas_voluntariado, public.codigos_autenticacao, public.doacao_stripe_events,
    public.doacoes, public.stripe_accounts
TO anon, authenticated;

GRANT ALL PRIVILEGES ON SEQUENCE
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
TO anon, authenticated;

GRANT EXECUTE ON FUNCTION public.guard_support_conversation_identity() TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.prevent_support_history_mutation() TO anon, authenticated;

-- Reverses the targeted RLS enablement only after the guard above confirms no policy
-- was added since the remediation. This restores the audited RLS-off state.
ALTER TABLE public.usuarios DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.sessoes_usuario DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.usuario_roles DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.roles DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.oscs DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.osc_membros DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.osc_ods DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.osc_causas DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.post DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_causas DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.preferencias_acessibilidade DISABLE ROW LEVEL SECURITY;
ALTER TABLE public.vagas_voluntariado DISABLE ROW LEVEL SECURITY;

ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    GRANT ALL PRIVILEGES ON TABLES TO anon, authenticated;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    GRANT ALL PRIVILEGES ON SEQUENCES TO anon, authenticated;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres IN SCHEMA public
    GRANT EXECUTE ON FUNCTIONS TO anon, authenticated;
ALTER DEFAULT PRIVILEGES FOR ROLE postgres
    GRANT EXECUTE ON FUNCTIONS TO PUBLIC;

COMMIT;
