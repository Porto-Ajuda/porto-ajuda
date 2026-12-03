-- Additive Hibernate compatibility repair for the audited schema.
-- Does not change donation rows or existing PIX/Stripe values.
-- Apply only after reviewing 20261204_direct_donation_compat_preflight_readonly.sql.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '2min';

DO $preflight$
DECLARE
    legacy_column_count integer;
BEGIN
    IF current_database() <> 'postgres' OR current_user <> 'postgres' THEN
        RAISE EXCEPTION 'Wrong database/role; verify development destination and object owner before applying';
    END IF;

    IF to_regclass('public.doacoes') IS NULL
       OR to_regclass('public.stripe_accounts') IS NULL
       OR to_regclass('public.oscs') IS NULL
       OR to_regclass('public.doacao_stripe_events') IS NULL THEN
        RAISE EXCEPTION 'Required donation tables are missing; do not apply this repair';
    END IF;

    IF (SELECT pg_get_userbyid(relowner) FROM pg_class WHERE oid = 'public.doacoes'::regclass) <> 'postgres'
       OR (SELECT pg_get_userbyid(relowner) FROM pg_class WHERE oid = 'public.stripe_accounts'::regclass) <> 'postgres' THEN
        RAISE EXCEPTION 'Unexpected table owner; review permissions and stop';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='doacoes'
          AND column_name='stripe_session_id' AND data_type='character varying'
          AND character_maximum_length=255 AND is_nullable='YES'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='doacoes'
          AND column_name='stripe_payment_intent_id' AND data_type='character varying'
          AND character_maximum_length=255 AND is_nullable='YES'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='doacoes'
          AND column_name='stripe_account_id' AND data_type='character varying'
          AND character_maximum_length=255 AND is_nullable='YES'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='doacoes'
          AND column_name='stripe_livemode' AND data_type='boolean' AND is_nullable='NO'
    ) THEN
        RAISE EXCEPTION 'Direct-Stripe schema differs from the audited state; do not apply this repair';
    END IF;

    SELECT count(*) INTO legacy_column_count
    FROM information_schema.columns
    WHERE table_schema='public' AND table_name='doacoes'
      AND column_name IN ('mensagem','txid','end2end_id','pix_copia_cola','qrcode','payload_webhook');
    IF legacy_column_count <> 0 THEN
        RAISE EXCEPTION 'Legacy columns changed since preflight; inspect exact types before applying';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='oscs'
          AND column_name='id' AND data_type='integer'
    ) OR NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema='public' AND table_name='stripe_accounts'
          AND column_name='id_osc' AND data_type='bigint'
    ) THEN
        RAISE EXCEPTION 'OSC identifier types changed since preflight; stop and review';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid='public.stripe_accounts'::regclass
          AND conname='fk_stripe_accounts_osc'
          AND convalidated
          AND pg_get_constraintdef(oid)='FOREIGN KEY (id_osc) REFERENCES oscs(id)'
    ) THEN
        RAISE EXCEPTION 'Expected stripe_accounts foreign key differs; do not alter it';
    END IF;

    IF to_regclass('public.uq_doacoes_txid_compat') IS NOT NULL
       OR to_regclass('public.uq_doacoes_end2end_compat') IS NOT NULL THEN
        RAISE EXCEPTION 'A compatibility index name is already in use; inspect it before applying';
    END IF;
END
$preflight$;

-- Restore nullable legacy fields required by the existing Doacao entity.
-- No historical value is synthesized; existing rows receive NULL for these columns.
ALTER TABLE public.doacoes
    ADD COLUMN mensagem TEXT,
    ADD COLUMN txid VARCHAR(64),
    ADD COLUMN end2end_id VARCHAR(40),
    ADD COLUMN pix_copia_cola TEXT,
    ADD COLUMN qrcode TEXT,
    ADD COLUMN payload_webhook JSONB;

CREATE UNIQUE INDEX uq_doacoes_txid_compat
    ON public.doacoes (txid);
CREATE UNIQUE INDEX uq_doacoes_end2end_compat
    ON public.doacoes (end2end_id);

-- Match the JoinColumn type inferred from Osc.id (Integer) in StripeAccounts.
-- The existing foreign key guarantees every stored id_osc references an int4 key.
ALTER TABLE public.stripe_accounts
    DROP CONSTRAINT fk_stripe_accounts_osc;
ALTER TABLE public.stripe_accounts
    ALTER COLUMN id_osc TYPE INTEGER USING id_osc::INTEGER;
ALTER TABLE public.stripe_accounts
    ADD CONSTRAINT fk_stripe_accounts_osc
    FOREIGN KEY (id_osc) REFERENCES public.oscs(id);

COMMIT;
