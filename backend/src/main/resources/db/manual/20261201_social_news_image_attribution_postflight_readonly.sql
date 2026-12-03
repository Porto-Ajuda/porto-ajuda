-- Read-only postflight for 20261201_social_news_image_attribution.sql
SELECT column_name, data_type, character_maximum_length, is_nullable
  FROM information_schema.columns
 WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
   AND column_name IN ('image_url','image_author','image_credit','image_caption','image_authorization_evidence')
 ORDER BY ordinal_position;
SELECT count(*) AS published_without_image_metadata
  FROM public.noticias_sociais
 WHERE status = 'PUBLISHED' AND image_url IS NOT NULL
   AND (image_authorization_evidence IS NULL OR image_credit IS NULL AND image_author IS NULL);
SELECT status, count(*) AS article_count
  FROM public.noticias_sociais
 GROUP BY status ORDER BY status;
