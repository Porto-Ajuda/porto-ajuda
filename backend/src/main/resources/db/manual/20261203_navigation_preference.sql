-- Additive account preference. Execute manually only after reviewing preflight results.
BEGIN;

ALTER TABLE public.preferencias_acessibilidade
    ADD COLUMN aplicativo_navegacao VARCHAR(20) NOT NULL DEFAULT 'ALWAYS_ASK';

ALTER TABLE public.preferencias_acessibilidade
    ADD CONSTRAINT ck_preferencias_acessibilidade_aplicativo_navegacao
    CHECK (aplicativo_navegacao IN ('ALWAYS_ASK', 'GOOGLE_MAPS', 'WAZE', 'UBER'));

COMMIT;
