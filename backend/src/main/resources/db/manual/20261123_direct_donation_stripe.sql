-- Persist direct donation checkout references and deduplicate signed Stripe events.
BEGIN;
SET LOCAL lock_timeout='5s';
SET LOCAL statement_timeout='2min';

DO $preflight$
BEGIN
    IF to_regclass('public.doacoes') IS NULL THEN
        RAISE EXCEPTION 'Preflight: public.doacoes is missing.';
    END IF;
    IF NOT (
        SELECT count(*) = 3
          FROM information_schema.columns
         WHERE table_schema = 'public'
           AND table_name = 'doacoes'
           AND column_name IN ('txid', 'end2end_id', 'pix_copia_cola')
    ) THEN
        RAISE EXCEPTION 'Preflight: expected legacy PIX columns are missing; review the donation schema before applying this migration.';
    END IF;
END
$preflight$;

-- New Stripe rows have no PIX payload. Keep historic PIX values but allow
-- these columns to be NULL for the separate Stripe checkout path.
ALTER TABLE public.doacoes
    ALTER COLUMN txid DROP NOT NULL,
    ALTER COLUMN end2end_id DROP NOT NULL,
    ALTER COLUMN pix_copia_cola DROP NOT NULL;

ALTER TABLE public.doacoes
    ADD COLUMN IF NOT EXISTS stripe_session_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS stripe_payment_intent_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS stripe_account_id VARCHAR(255),
    ADD COLUMN IF NOT EXISTS stripe_livemode BOOLEAN NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX IF NOT EXISTS uq_doacoes_stripe_session ON public.doacoes(stripe_session_id) WHERE stripe_session_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_doacoes_stripe_payment_intent ON public.doacoes(stripe_payment_intent_id) WHERE stripe_payment_intent_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.doacao_stripe_events (
    event_id VARCHAR(255) PRIMARY KEY,
    event_type VARCHAR(120) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMIT;
