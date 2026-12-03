-- Read-only postflight. Confirms mapped columns, identifier type and indexes.
BEGIN TRANSACTION READ ONLY;

SELECT current_database() AS database_name,
       current_user AS effective_role,
       current_setting('transaction_read_only') AS transaction_read_only;

SELECT table_name, column_name, data_type, udt_name, character_maximum_length,
       numeric_precision, numeric_scale, is_nullable
FROM information_schema.columns
WHERE table_schema = 'public'
  AND (
      (table_name = 'doacoes' AND column_name IN (
          'mensagem','txid','end2end_id','pix_copia_cola','qrcode','payload_webhook',
          'stripe_session_id','stripe_payment_intent_id','stripe_account_id','stripe_livemode'
      ))
      OR (table_name = 'stripe_accounts' AND column_name = 'id_osc')
      OR (table_name = 'oscs' AND column_name = 'id')
  )
ORDER BY table_name, column_name;

SELECT tablename, indexname, indexdef
FROM pg_indexes
WHERE schemaname = 'public'
  AND tablename = 'doacoes'
  AND indexname IN ('uq_doacoes_txid_compat','uq_doacoes_end2end_compat',
                    'uq_doacoes_stripe_session','uq_doacoes_stripe_payment_intent')
ORDER BY indexname;

SELECT conrelid::regclass AS table_name, conname,
       convalidated, pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE conrelid = 'public.stripe_accounts'::regclass
  AND conname IN ('fk_stripe_accounts_osc','uk_oscs_stripe_osc')
ORDER BY conname;

-- This repair does not touch ownership, RLS, grants, or any row values.
SELECT c.relname AS table_name, c.relrowsecurity AS rls_enabled,
       c.relforcerowsecurity AS force_rls, pg_get_userbyid(c.relowner) AS owner
FROM pg_class c
JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relname IN ('doacoes','stripe_accounts');

ROLLBACK;
