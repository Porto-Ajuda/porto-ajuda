-- Read-only preflight for 20261201_social_news_image_attribution.sql
SELECT to_regclass('public.noticias_sociais') AS social_news_table;
SELECT column_name, data_type, character_maximum_length, is_nullable
  FROM information_schema.columns
 WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
   AND column_name IN ('image_url','image_author','image_credit','image_caption','image_authorization_evidence')
 ORDER BY ordinal_position;
SELECT required.column_name, required.expected_type,
       CASE WHEN actual.column_name IS NULL THEN 'MISSING' ELSE
            format_type(pg_attribute.atttypid, pg_attribute.atttypmod) END AS actual_type
  FROM (VALUES
       ('image_author', 'character varying(250)'),
       ('image_credit', 'character varying(500)'),
       ('image_caption', 'character varying(800)'),
       ('image_authorization_evidence', 'text')
  ) AS required(column_name, expected_type)
  LEFT JOIN information_schema.columns actual
    ON actual.table_schema='public' AND actual.table_name='noticias_sociais'
   AND actual.column_name=required.column_name
  LEFT JOIN pg_attribute
    ON pg_attribute.attrelid=to_regclass('public.noticias_sociais')
   AND pg_attribute.attname=required.column_name AND pg_attribute.attnum > 0 AND NOT pg_attribute.attisdropped
 ORDER BY required.column_name;
SELECT status, publication_mode, count(*) AS article_count,
       count(*) FILTER (WHERE image_url IS NOT NULL) AS rows_with_image
  FROM public.noticias_sociais
 GROUP BY status, publication_mode
 ORDER BY status, publication_mode;
