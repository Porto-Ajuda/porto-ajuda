package com.portoajuda.aplicacao_osc.socialnews;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Explicit SQL adapter. Its tables are provisioned only by the supplied, unexecuted manual migration. */
@Repository
public class SocialNewsRepository {
    private static final String ARTICLE_COLUMNS = "id, canonical_url, content_hash, headline, summary, source_name, published_at, "
            + "expires_at, municipality, cause_id, relevance_score, classification_justification, geographic_evidence, status, "
            + "moderation_reason, verified_at, image_url, image_author, image_credit, image_caption, image_authorization_evidence, publication_mode, submission_method, source_class, geographic_scope, "
            + "state_code, social_relevance_score";
    private static final String LEGACY_ARTICLE_COLUMNS = "id, canonical_url, content_hash, headline, summary, source_name, published_at, "
            + "expires_at, municipality, cause_id, relevance_score, classification_justification, geographic_evidence, status, "
            + "moderation_reason, verified_at, image_url, NULL::text AS image_author, NULL::text AS image_credit, "
            + "NULL::text AS image_caption, NULL::text AS image_authorization_evidence, publication_mode, submission_method, source_class, "
            + "geographic_scope, state_code, social_relevance_score";
    private final JdbcTemplate jdbc;
    private final JsonMapper mapper;
    private volatile Boolean imageAttributionColumnsPresent;

    public SocialNewsRepository(JdbcTemplate jdbc, JsonMapper mapper) {
        javax.sql.DataSource dataSource = jdbc.getDataSource();
        if (dataSource == null) {
            this.jdbc = jdbc;
        } else {
            this.jdbc = new JdbcTemplate(dataSource);
            this.jdbc.setQueryTimeout(4);
        }
        this.mapper = mapper;
    }

    @Transactional
    public boolean tryAcquireRefreshLease(UUID token, Instant now, Instant leaseUntil,
            boolean manual, LocalDate today, int dailyManualLimit) {
        int updated = jdbc.update("""
                UPDATE public.noticias_sociais_refresh_state
                   SET lease_token = ?, lease_expires_at = ?, last_attempt_at = ?,
                       last_attempt_status = 'RUNNING', last_error_code = NULL, updated_at = NOW(),
                       manual_refresh_day = CASE WHEN ? THEN ?::date ELSE manual_refresh_day END,
                       manual_refresh_count = CASE WHEN ? THEN
                           CASE WHEN manual_refresh_day = ?::date THEN manual_refresh_count + 1 ELSE 1 END
                           ELSE manual_refresh_count END
                 WHERE id = 1 AND (lease_token IS NULL OR lease_expires_at <= ?)
                   AND (NOT ? OR manual_refresh_day IS NULL OR manual_refresh_day <> ?::date
                        OR manual_refresh_count < ?)
                """, token, Timestamp.from(leaseUntil), Timestamp.from(now),
                manual, today, manual, today, Timestamp.from(now), manual, today, dailyManualLimit);
        if (updated != 1) return false;
        jdbc.update("INSERT INTO public.noticias_sociais_refresh_runs (run_id, trigger_type, status, started_at) VALUES (?, ?, 'RUNNING', ?)",
                token, manual ? "MANUAL" : "SCHEDULED", Timestamp.from(now));
        return true;
    }

    @Transactional
    public void finishRefresh(UUID token, Instant finishedAt, boolean success, boolean partial,
            String errorCode, int discovered, int accepted, int providerRequests, int feedRequests,
            Map<String, Integer> rejectionCounts) {
        String json = toJson(rejectionCounts);
        String status = success ? (partial ? "PARTIAL" : "SUCCEEDED") : "FAILED";
        int updated = jdbc.update("""
                UPDATE public.noticias_sociais_refresh_state
                   SET lease_token = NULL, lease_expires_at = NULL,
                       last_attempt_status = ?, last_error_code = ?,
                       last_success_at = CASE WHEN ? THEN ? ELSE last_success_at END,
                       last_discovered = ?, last_accepted = ?, last_provider_requests = ?, last_feed_requests = ?,
                       last_duplicate_count = ?, last_rejection_counts = ?::jsonb,
                       updated_at = NOW()
                 WHERE id = 1 AND lease_token = ?
                """, status,
                errorCode, success, Timestamp.from(finishedAt), discovered, accepted, providerRequests, feedRequests,
                duplicateCount(rejectionCounts), json, token);
        if (updated == 1) jdbc.update("""
                UPDATE public.noticias_sociais_refresh_runs
                   SET status = ?, finished_at = ?, discovered = ?, accepted = ?, provider_requests = ?, feed_requests = ?,
                       duplicate_count = ?, rejected_count = ?, error_code = ?, rejection_counts = ?::jsonb
                 WHERE run_id = ? AND status = 'RUNNING'
                """, status, Timestamp.from(finishedAt), discovered, accepted, providerRequests, feedRequests,
                duplicateCount(rejectionCounts), rejectionCount(rejectionCounts), errorCode, json, token);
    }

    /** Updates live progress only while this run still owns the distributed lease. */
    @Transactional
    public boolean updateRefreshProgress(UUID token, Map<String, Integer> rejectionCounts) {
        String json = toJson(rejectionCounts);
        int state = jdbc.update("""
                UPDATE public.noticias_sociais_refresh_state
                   SET last_rejection_counts = ?::jsonb, updated_at = NOW()
                 WHERE id = 1 AND lease_token = ? AND lease_expires_at > NOW()
                """, json, token);
        if (state == 1) jdbc.update("""
                UPDATE public.noticias_sociais_refresh_runs
                   SET rejection_counts = ?::jsonb
                 WHERE run_id = ? AND status = 'RUNNING'
                """, json, token);
        return state == 1;
    }

    public SocialNewsRefreshStatus status(Instant now) {
        return jdbc.queryForObject("""
                SELECT last_attempt_at, last_success_at,
                       CASE WHEN last_attempt_status = 'RUNNING' AND NOT (lease_token IS NOT NULL AND lease_expires_at > ?)
                            THEN 'EXECUTION_LEASE_EXPIRED' ELSE last_error_code END AS last_error_code,
                       CASE WHEN last_attempt_status = 'RUNNING' AND NOT (lease_token IS NOT NULL AND lease_expires_at > ?)
                            THEN 'INTERRUPTED' ELSE last_attempt_status END AS last_attempt_status,
                       last_discovered, last_accepted, last_provider_requests, last_feed_requests,
                       last_duplicate_count, last_rejection_counts,
                       (lease_token IS NOT NULL AND lease_expires_at > ?) AS refresh_running
                  FROM public.noticias_sociais_refresh_state WHERE id = 1
                """, (rs, row) -> statusRow(rs, now), Timestamp.from(now), Timestamp.from(now), Timestamp.from(now));
    }

    public List<SocialNewsRefreshRun> recentRuns(int limit) {
        return jdbc.query("""
                SELECT run.run_id, run.trigger_type,
                       CASE WHEN run.status = 'RUNNING' AND run.started_at < state.last_attempt_at
                                  THEN 'INTERRUPTED'
                            WHEN run.status = 'RUNNING' AND (state.lease_token IS NULL OR state.lease_expires_at <= NOW())
                                  THEN 'INTERRUPTED' ELSE run.status END AS status,
                       run.started_at, run.finished_at, run.discovered, run.accepted,
                       run.provider_requests, run.feed_requests, run.duplicate_count, run.rejected_count,
                       CASE WHEN run.status = 'RUNNING' AND (run.started_at < state.last_attempt_at
                                  OR state.lease_token IS NULL OR state.lease_expires_at <= NOW())
                            THEN COALESCE(run.error_code, 'EXECUTION_LEASE_EXPIRED') ELSE run.error_code END AS error_code,
                       run.rejection_counts
                  FROM public.noticias_sociais_refresh_runs run
                  CROSS JOIN public.noticias_sociais_refresh_state state
                 ORDER BY run.started_at DESC LIMIT ?
                """, (rs, row) -> {
            String rawJson = rs.getString("rejection_counts");
            Map<String, Integer> counts;
            try {
                @SuppressWarnings("unchecked") Map<String, Integer> parsed = mapper.readValue(rawJson, Map.class);
                counts = parsed == null ? Map.of() : Map.copyOf(parsed);
            } catch (Exception malformed) { counts = Map.of(); }
            return new SocialNewsRefreshRun(rs.getObject("run_id", UUID.class), rs.getString("trigger_type"),
                    rs.getString("status"), instant(rs, "started_at"), instant(rs, "finished_at"),
                    rs.getInt("discovered"), rs.getInt("accepted"), rs.getInt("provider_requests"),
                    rs.getInt("feed_requests"),
                    rs.getInt("duplicate_count"), rs.getInt("rejected_count"), rs.getString("error_code"), counts);
        }, limit);
    }

    public long publicFeedCount(Instant snapshotAt) {
        Long count = jdbc.queryForObject("""
                SELECT count(*) FROM public.noticias_sociais
                 WHERE status = 'PUBLISHED' AND created_at <= ?
                """, Long.class, Timestamp.from(snapshotAt));
        return count == null ? 0 : count;
    }

    public List<SocialNewsArticle> publicFeedPage(Instant snapshotAt, int limit, int offset) {
        return jdbc.query("SELECT " + articleColumns() + " FROM public.noticias_sociais "
                + "WHERE status = 'PUBLISHED' AND created_at <= ? "
                + "ORDER BY published_at DESC, id DESC LIMIT ? OFFSET ?",
                this::articleRow, Timestamp.from(snapshotAt), limit, offset);
    }

    /** RSS is intentionally a small latest-items view, separate from the full public history. */
    public List<SocialNewsArticle> publicRssFeed(Instant snapshotAt, int maxArticles) {
        return jdbc.query("SELECT " + articleColumns() + " FROM public.noticias_sociais "
                + "WHERE status = 'PUBLISHED' AND created_at <= ? "
                + "ORDER BY published_at DESC, id DESC LIMIT ?",
                this::articleRow, Timestamp.from(snapshotAt), maxArticles);
    }

    /** Read-only enrichment candidates; moderated rows and already enriched rows are intentionally excluded. */
    public List<SocialNewsArticle> publishedImageEnrichmentCandidates(int limit) {
        if (limit < 1 || limit > 10) throw new IllegalArgumentException("IMAGE_ENRICHMENT_LIMIT_INVALID");
        return jdbc.query("""
                SELECT id, canonical_url, content_hash, headline, summary, source_name, published_at,
                       expires_at, municipality, cause_id, relevance_score, classification_justification,
                       geographic_evidence, status, moderation_reason, verified_at, image_url,
                       NULL::text AS image_author, NULL::text AS image_credit, NULL::text AS image_caption,
                       NULL::text AS image_authorization_evidence, publication_mode, submission_method,
                       source_class, geographic_scope, state_code, social_relevance_score
                  FROM public.noticias_sociais
                 WHERE status = 'PUBLISHED' AND publication_mode = 'LICENSED_REPRODUCTION' AND image_url IS NULL
                 ORDER BY id ASC LIMIT ?
                """, this::articleRow, limit);
    }

    /** Idempotent compare-and-set: only fills image fields on an unchanged, published, licensed article. */
    public boolean updatePublishedImageMetadata(long id, String url, String author, String credit,
            String caption, String authorizationEvidence) {
        if (!imageAttributionColumnsAvailable() || url == null || authorizationEvidence == null
                || author == null && credit == null) return false;
        return jdbc.update("""
                UPDATE public.noticias_sociais
                   SET image_url = ?, image_author = ?, image_credit = ?, image_caption = ?,
                       image_authorization_evidence = ?
                 WHERE id = ? AND status = 'PUBLISHED' AND publication_mode = 'LICENSED_REPRODUCTION'
                   AND image_url IS NULL AND image_author IS NULL AND image_credit IS NULL
                   AND image_caption IS NULL AND image_authorization_evidence IS NULL
                """, url, author, credit, caption, authorizationEvidence, id) == 1;
    }

    public List<SocialNewsArticle> adminArticles(String status, String query, int limit, int offset) {
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        if (status == null) {
            String sql = "SELECT " + articleColumns() + " FROM public.noticias_sociais " + """
                     WHERE (? = '' OR POSITION(? IN LOWER(headline)) > 0
                         OR POSITION(? IN LOWER(source_name)) > 0
                         OR POSITION(? IN LOWER(COALESCE(municipality,''))) > 0
                         OR POSITION(? IN LOWER(cause_id)) > 0)
                     ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                    """;
            return jdbc.query(sql, this::articleRow, normalizedQuery, normalizedQuery, normalizedQuery,
                    normalizedQuery, normalizedQuery, limit, offset);
        }
        String sql = "SELECT " + articleColumns() + " FROM public.noticias_sociais " + """
                 WHERE status = ? AND (? = '' OR POSITION(? IN LOWER(headline)) > 0
                     OR POSITION(? IN LOWER(source_name)) > 0
                     OR POSITION(? IN LOWER(COALESCE(municipality,''))) > 0
                     OR POSITION(? IN LOWER(cause_id)) > 0)
                 ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """;
        return jdbc.query(sql, this::articleRow, status, normalizedQuery, normalizedQuery, normalizedQuery,
                normalizedQuery, normalizedQuery, limit, offset);
    }

    public long countPublishedArticles() {
        Long count = jdbc.queryForObject("SELECT count(*) FROM public.noticias_sociais WHERE status='PUBLISHED'", Long.class);
        return count == null ? 0 : count;
    }

    /** Recent rows bound fuzzy comparison; global unique constraints protect exact duplicates in all history. */
    public List<KnownArticle> knownArticles(Instant since) {
        return jdbc.query("""
                SELECT canonical_url, content_hash, headline, summary, municipality, cause_id, state_code, geographic_scope, published_at, status
                  FROM public.noticias_sociais
                 WHERE published_at >= ?
                """, (rs, row) -> new KnownArticle(rs.getString("canonical_url"), rs.getString("content_hash"),
                rs.getString("headline"), rs.getString("summary"), rs.getString("municipality"),
                rs.getString("cause_id"), rs.getString("state_code"), rs.getString("geographic_scope"), instant(rs, "published_at"),
                rs.getString("status")), Timestamp.from(since));
    }

    /** Checks canonical URL duplicates against the complete permanent history in one bounded query. */
    public Set<String> existingCanonicalUrls(List<String> urls) {
        List<String> clean = urls == null ? List.of() : urls.stream().filter(java.util.Objects::nonNull).distinct().limit(150).toList();
        if (clean.isEmpty()) return Set.of();
        String placeholders = String.join(",", java.util.Collections.nCopies(clean.size(), "?"));
        return new HashSet<>(jdbc.queryForList("SELECT canonical_url FROM public.noticias_sociais WHERE canonical_url IN (" + placeholders + ")",
                String.class, clean.toArray()));
    }

    /** Insert-only: no conflict path can change an administratively hidden/blocked row. */
    public boolean insert( SocialNewsArticleValidator.ValidatedArticle article) {
        if (!imageAttributionColumnsAvailable()) {
            return jdbc.update("""
                    INSERT INTO public.noticias_sociais
                        (canonical_url, content_hash, headline, summary, source_name, published_at, expires_at,
                         municipality, cause_id, relevance_score, classification_justification, geographic_evidence,
                         status, verified_at, image_url, publication_mode, submission_method, source_class,
                         geographic_scope, state_code, social_relevance_score)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, NULL, 'LICENSED_REPRODUCTION', 'RSS_ATOM', 'LICENSED_JOURNALISTIC', ?, ?, ?)
                    ON CONFLICT DO NOTHING
                    """, article.canonicalUrl(), article.contentHash(), article.headline(), article.summary(),
                    article.sourceName(), Timestamp.from(article.publishedAt()), Timestamp.from(article.expiresAt()),
                    article.municipality(), article.causeId(), article.relevanceScore(),
                    article.classificationJustification(), article.geographicEvidence(), Timestamp.from(article.verifiedAt()),
                    article.geographicScope(), article.stateCode(), article.socialRelevanceScore()) == 1;
        }
        return jdbc.update("""
                INSERT INTO public.noticias_sociais
                    (canonical_url, content_hash, headline, summary, source_name, published_at, expires_at,
                     municipality, cause_id, relevance_score, classification_justification, geographic_evidence,
                     status, verified_at, image_url, image_author, image_credit, image_caption, image_authorization_evidence, publication_mode, submission_method, source_class,
                     geographic_scope, state_code, social_relevance_score)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, ?, ?, ?, ?, ?, 'LICENSED_REPRODUCTION', 'RSS_ATOM', 'LICENSED_JOURNALISTIC', ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, article.canonicalUrl(), article.contentHash(), article.headline(), article.summary(),
                article.sourceName(), Timestamp.from(article.publishedAt()), Timestamp.from(article.expiresAt()),
                article.municipality(), article.causeId(), article.relevanceScore(),
                article.classificationJustification(), article.geographicEvidence(), Timestamp.from(article.verifiedAt()), article.imageUrl(),
                article.imageAuthor(), article.imageCredit(), article.imageCaption(), article.imageAuthorizationEvidence(),
                article.geographicScope(), article.stateCode(), article.socialRelevanceScore()) == 1;
    }

    @Transactional
    public boolean insertReference(SocialNewsArticleValidator.ValidatedArticle article, String sourceClass) {
        if (!imageAttributionColumnsAvailable()) {
            return jdbc.update("""
                    INSERT INTO public.noticias_sociais
                        (canonical_url, content_hash, headline, summary, source_name, published_at, expires_at,
                         municipality, cause_id, relevance_score, classification_justification, geographic_evidence,
                         status, verified_at, image_url, publication_mode, submission_method, source_class,
                         geographic_scope, state_code, social_relevance_score)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, ?, 'REFERENCE_ONLY', 'MANUAL_EDITORIAL', ?, ?, ?, ?)
                    ON CONFLICT DO NOTHING
                    """, article.canonicalUrl(), article.contentHash(), article.headline(), article.summary(),
                    article.sourceName(), Timestamp.from(article.publishedAt()), Timestamp.from(article.expiresAt()),
                    article.municipality(), article.causeId(), article.relevanceScore(),
                    article.classificationJustification(), article.geographicEvidence(), Timestamp.from(article.verifiedAt()),
                    article.imageUrl(), sourceClass, article.geographicScope(), article.stateCode(), article.socialRelevanceScore()) == 1;
        }
        return jdbc.update("""
                INSERT INTO public.noticias_sociais
                    (canonical_url, content_hash, headline, summary, source_name, published_at, expires_at,
                     municipality, cause_id, relevance_score, classification_justification, geographic_evidence,
                     status, verified_at, image_url, image_author, image_credit, image_caption, image_authorization_evidence, publication_mode, submission_method, source_class,
                     geographic_scope, state_code, social_relevance_score)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, ?, NULL, NULL, NULL, NULL, 'REFERENCE_ONLY', 'MANUAL_EDITORIAL', ?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, article.canonicalUrl(), article.contentHash(), article.headline(), article.summary(),
                article.sourceName(), Timestamp.from(article.publishedAt()), Timestamp.from(article.expiresAt()),
                article.municipality(), article.causeId(), article.relevanceScore(),
                article.classificationJustification(), article.geographicEvidence(), Timestamp.from(article.verifiedAt()),
                article.imageUrl(), sourceClass, article.geographicScope(), article.stateCode(), article.socialRelevanceScore()) == 1;
    }

    public String changeStatus(long id, String newStatus, String reason) {
        return jdbc.query("""
                WITH current AS (
                    SELECT id, status FROM public.noticias_sociais WHERE id = ? FOR UPDATE
                ), updated AS (
                    UPDATE public.noticias_sociais AS article
                       SET status = ?, moderation_reason = ?, updated_at = NOW()
                      FROM current
                     WHERE article.id = current.id
                 RETURNING current.status AS previous_status
                )
                SELECT previous_status FROM updated
                """, rs -> rs.next() ? rs.getString(1) : null, id, newStatus, reason);
    }

    /** Restores only an administratively hidden article; blocked rows remain immutable to this action. */
    public boolean restoreHiddenArticle(long id) {
        return jdbc.update("""
                UPDATE public.noticias_sociais
                   SET status = 'PUBLISHED', moderation_reason = NULL, updated_at = NOW()
                 WHERE id = ? AND status = 'HIDDEN'
                """, id) == 1;
    }

    private SocialNewsRefreshStatus statusRow(ResultSet rs, Instant now) throws SQLException {
        String rawJson = rs.getString("last_rejection_counts");
        Map<String, Integer> rejectionCounts;
        try {
            @SuppressWarnings("unchecked") Map<String, Integer> parsed = mapper.readValue(rawJson, Map.class);
            rejectionCounts = parsed == null ? Map.of() : Map.copyOf(parsed);
        } catch (Exception malformed) {
            rejectionCounts = Map.of();
        }
        return new SocialNewsRefreshStatus(instant(rs, "last_attempt_at"), instant(rs, "last_success_at"),
                rs.getString("last_error_code"), rs.getString("last_attempt_status"),
                rs.getInt("last_discovered"), rs.getInt("last_accepted"), rs.getInt("last_provider_requests"),
                rs.getInt("last_feed_requests"),
                rs.getInt("last_duplicate_count"), rejectionCount(rejectionCounts), rejectionCounts,
                rs.getBoolean("refresh_running"), SocialNewsRefreshProgress.from(rejectionCounts,
                        instant(rs, "last_attempt_at"), now, rejectionCounts.getOrDefault("PROGRESS__TIMED_OUT", 0) > 0));
    }

    private static int duplicateCount(Map<String, Integer> counts) {
        if (counts == null) return 0;
        return counts.entrySet().stream().filter(entry -> entry.getKey().startsWith("DUPLICATE"))
                .mapToInt(Map.Entry::getValue).sum();
    }

    private static int rejectionCount(Map<String, Integer> counts) {
        if (counts == null) return 0;
        return counts.entrySet().stream().filter(entry -> !entry.getKey().startsWith("METRIC__")
                        && !entry.getKey().startsWith("PROGRESS__"))
                .mapToInt(Map.Entry::getValue).sum();
    }

    private SocialNewsArticle articleRow(ResultSet rs, int row) throws SQLException {
        return new SocialNewsArticle(rs.getLong("id"), rs.getString("canonical_url"), rs.getString("content_hash"),
                rs.getString("headline"), rs.getString("summary"), rs.getString("source_name"),
                instant(rs, "published_at"), instant(rs, "expires_at"), rs.getString("municipality"),
                rs.getString("cause_id"), rs.getInt("relevance_score"),
                rs.getString("classification_justification"), rs.getString("geographic_evidence"), rs.getString("status"),
                rs.getString("moderation_reason"), instant(rs, "verified_at"), rs.getString("image_url"),
                rs.getString("publication_mode"), rs.getString("submission_method"), rs.getString("source_class"),
                rs.getString("geographic_scope"), rs.getString("state_code"),
                rs.getObject("social_relevance_score") == null ? null : rs.getInt("social_relevance_score"),
                rs.getString("image_author"), rs.getString("image_credit"), rs.getString("image_caption"),
                rs.getString("image_authorization_evidence"));
    }

    private String articleColumns() {
        return imageAttributionColumnsAvailable() ? ARTICLE_COLUMNS : LEGACY_ARTICLE_COLUMNS;
    }

    private boolean imageAttributionColumnsAvailable() {
        Boolean available = imageAttributionColumnsPresent;
        if (available != null) return available;
        synchronized (this) {
            if (imageAttributionColumnsPresent == null) {
                Boolean found = jdbc.queryForObject("""
                        SELECT count(*) = 4 FROM information_schema.columns
                         WHERE table_schema = 'public' AND table_name = 'noticias_sociais'
                           AND column_name IN ('image_author','image_credit','image_caption','image_authorization_evidence')
                        """, Boolean.class);
                imageAttributionColumnsPresent = Boolean.TRUE.equals(found);
            }
            return imageAttributionColumnsPresent;
        }
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private String toJson(Map<String, Integer> value) {
        try { return mapper.writeValueAsString(value == null ? Map.of() : value); }
        catch (JacksonException malformed) { throw new IllegalArgumentException("Resumo de coleta inválido."); }
    }

    public record KnownArticle(String canonicalUrl, String contentHash, String headline, String summary,
            String municipality, String causeId, String stateCode, String geographicScope, Instant publishedAt, String status) {
        public KnownArticle(String canonicalUrl, String contentHash, String headline,
                String municipality, Instant publishedAt, String status) {
            this(canonicalUrl, contentHash, headline, null, municipality, null, null,
                    municipality == null ? "NATIONAL" : "REGIONAL", publishedAt, status);
        }
    }
}
