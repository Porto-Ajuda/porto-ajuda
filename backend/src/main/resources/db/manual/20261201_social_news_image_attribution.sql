-- Additive image-credit metadata for social news. Review and apply manually only after approval.
-- Does not touch article IDs, editorial content, dates, moderation state, ownership, grants, or RLS.
BEGIN;

DO $$
DECLARE
    expected RECORD;
    actual_type TEXT;
BEGIN
    IF to_regclass('public.noticias_sociais') IS NULL THEN
        RAISE EXCEPTION 'Required table public.noticias_sociais is missing';
    END IF;
    FOR expected IN SELECT * FROM (VALUES
        ('image_author', 'character varying(250)'),
        ('image_credit', 'character varying(500)'),
        ('image_caption', 'character varying(800)'),
        ('image_authorization_evidence', 'text')
    ) AS specification(column_name, type_name)
    LOOP
        SELECT format_type(a.atttypid, a.atttypmod) INTO actual_type
          FROM pg_attribute a
         WHERE a.attrelid = 'public.noticias_sociais'::regclass
           AND a.attname = expected.column_name AND a.attnum > 0 AND NOT a.attisdropped;
        IF actual_type IS NOT NULL AND actual_type <> expected.type_name THEN
            RAISE EXCEPTION 'Unexpected type for public.noticias_sociais.%: %, expected %',
                expected.column_name, actual_type, expected.type_name;
        END IF;
    END LOOP;
END $$;

ALTER TABLE public.noticias_sociais
    ADD COLUMN IF NOT EXISTS image_author VARCHAR(250),
    ADD COLUMN IF NOT EXISTS image_credit VARCHAR(500),
    ADD COLUMN IF NOT EXISTS image_caption VARCHAR(800),
    ADD COLUMN IF NOT EXISTS image_authorization_evidence TEXT;

COMMENT ON COLUMN public.noticias_sociais.image_author IS 'Image author exactly as attributed by the original publisher';
COMMENT ON COLUMN public.noticias_sociais.image_credit IS 'Original image credit exactly as attributed by the publisher';
COMMENT ON COLUMN public.noticias_sociais.image_caption IS 'Publisher-provided original image caption';
COMMENT ON COLUMN public.noticias_sociais.image_authorization_evidence IS 'Basis for permitted noncommercial image reproduction';

COMMIT;
