-- Read-only preflight for the schema state audited on 2026-12-03.
-- Run in Supabase SQL Editor only after independently confirming the development project.
BEGIN TRANSACTION READ ONLY;

SELECT current_database() AS database_name,
       current_user AS effective_role,
       current_setting('transaction_read_only') AS transaction_read_only;

-- Expected audited state: public.doacoes and direct-Stripe columns/table exist,
-- while the six legacy columns still mapped by Doacao.java are absent.
SELECT table_name, column_name, data_type, udt_name, character_maximum_length,
       numeric_precision, numeric_scale, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'public'
  AND table_name IN ('doacoes', 'stripe_accounts', 'oscs')
ORDER BY table_name, ordinal_position;

SELECT to_regclass('public.doacao_stripe_events') AS stripe_event_table,
       to_regclass('public.uq_doacoes_stripe_session') AS stripe_session_index,
       to_regclass('public.uq_doacoes_stripe_payment_intent') AS stripe_intent_index;

SELECT c.relname AS table_name,
       pg_get_userbyid(c.relowner) AS owner,
       c.relrowsecurity AS rls_enabled,
       c.relforcerowsecurity AS force_rls
FROM pg_class c
JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public'
  AND c.relname IN ('doacoes', 'stripe_accounts');

SELECT conrelid::regclass AS table_name, conname,
       pg_get_constraintdef(oid) AS definition
FROM pg_constraint
WHERE conrelid IN (to_regclass('public.stripe_accounts'), to_regclass('public.doacoes'))
ORDER BY 1, 2;

ROLLBACK;
