package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Persisted in the existing refresh-history JSON column so a page reload can recover active progress. */
public record SocialNewsRefreshProgress(
        int stageCode,
        String stage,
        Instant startedAt,
        long elapsedSeconds,
        int maxExecutionSeconds,
        int configuredFeeds,
        int feedsProcessed,
        int feedsSucceeded,
        int feedsFailed,
        int feedsPending,
        int feedItemsDiscovered,
        int candidatesAnalyzed,
        int previouslyPublishedRejected,
        int crossPublisherDuplicates,
        int eligibleArticles,
        int articleRequests,
        int imagesVerified,
        int imageFallbacks,
        int newlyPublishedArticles,
        boolean timedOut) {

    public static SocialNewsRefreshProgress from(Map<String, Integer> values, Instant startedAt, Instant now,
            boolean timedOut) {
        if (values == null || !values.containsKey("PROGRESS__STAGE")) return null;
        int stageCode = number(values, "PROGRESS__STAGE");
        long elapsed = stageCode >= 9 ? number(values, "PROGRESS__ELAPSED_SECONDS")
                : startedAt == null || now == null ? 0 : Math.max(0, Duration.between(startedAt, now).toSeconds());
        int configured = number(values, "PROGRESS__FEEDS_CONFIGURED");
        int processed = number(values, "PROGRESS__FEEDS_PROCESSED");
        return new SocialNewsRefreshProgress(stageCode, stageName(stageCode), startedAt, elapsed,
                number(values, "PROGRESS__MAX_SECONDS"), configured, processed,
                number(values, "PROGRESS__FEEDS_SUCCEEDED"), number(values, "PROGRESS__FEEDS_FAILED"),
                Math.max(0, configured - processed), number(values, "PROGRESS__FEED_ITEMS"),
                number(values, "PROGRESS__CANDIDATES_ANALYZED"), number(values, "PROGRESS__PREVIOUS_DUPLICATES"),
                number(values, "PROGRESS__CROSS_PUBLISHER_DUPLICATES"), number(values, "PROGRESS__ELIGIBLE"),
                number(values, "PROGRESS__ARTICLE_REQUESTS"), number(values, "PROGRESS__IMAGES_VERIFIED"),
                number(values, "PROGRESS__IMAGE_FALLBACKS"), number(values, "PROGRESS__NEWLY_PUBLISHED"), timedOut);
    }

    public Map<String, Integer> toCounts() {
        Map<String, Integer> result = new HashMap<>();
        result.put("PROGRESS__STAGE", stageCode);
        result.put("PROGRESS__ELAPSED_SECONDS", Math.toIntExact(Math.min(Integer.MAX_VALUE, elapsedSeconds)));
        result.put("PROGRESS__MAX_SECONDS", maxExecutionSeconds);
        result.put("PROGRESS__FEEDS_CONFIGURED", configuredFeeds);
        result.put("PROGRESS__FEEDS_PROCESSED", feedsProcessed);
        result.put("PROGRESS__FEEDS_SUCCEEDED", feedsSucceeded);
        result.put("PROGRESS__FEEDS_FAILED", feedsFailed);
        result.put("PROGRESS__FEED_ITEMS", feedItemsDiscovered);
        result.put("PROGRESS__CANDIDATES_ANALYZED", candidatesAnalyzed);
        result.put("PROGRESS__PREVIOUS_DUPLICATES", previouslyPublishedRejected);
        result.put("PROGRESS__CROSS_PUBLISHER_DUPLICATES", crossPublisherDuplicates);
        result.put("PROGRESS__ELIGIBLE", eligibleArticles);
        result.put("PROGRESS__ARTICLE_REQUESTS", articleRequests);
        result.put("PROGRESS__IMAGES_VERIFIED", imagesVerified);
        result.put("PROGRESS__IMAGE_FALLBACKS", imageFallbacks);
        result.put("PROGRESS__NEWLY_PUBLISHED", newlyPublishedArticles);
        result.put("PROGRESS__TIMED_OUT", timedOut ? 1 : 0);
        return Map.copyOf(result);
    }

    public static String stageName(int code) {
        return switch (code) {
            case 1 -> "CONSULTING_SOURCES";
            case 2 -> "IDENTIFYING_NEWS";
            case 3 -> "CLASSIFYING_RELEVANCE";
            case 4 -> "DEDUPLICATING";
            case 5 -> "VERIFYING_PUBLICATIONS";
            case 6 -> "VERIFYING_IMAGES";
            case 7 -> "PUBLISHING";
            case 8 -> "FINALIZING";
            case 9 -> "COMPLETED";
            case 10 -> "COMPLETED_PARTIAL";
            case 11 -> "TIMED_OUT";
            case 12 -> "FAILED";
            case 13 -> "INTERRUPTED";
            default -> "IDLE";
        };
    }

    private static int number(Map<String, Integer> values, String key) {
        Integer value = values.get(key);
        return value == null ? 0 : Math.max(0, value);
    }
}
