package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.Map;

public record SocialNewsRefreshStatus(Instant lastAttemptAt, Instant lastSuccessAt, String lastErrorCode,
        String lastAttemptStatus, int lastDiscovered, int lastAccepted,
        int lastProviderRequests, int lastFeedRequests, int lastDuplicateCount, int lastRejectedCount,
        Map<String, Integer> rejectionCounts, boolean refreshRunning, SocialNewsRefreshProgress progress) {
    public SocialNewsRefreshStatus(Instant lastAttemptAt, Instant lastSuccessAt, String lastErrorCode,
            String lastAttemptStatus, int lastDiscovered, int lastAccepted,
            int lastProviderRequests, int lastFeedRequests, int lastDuplicateCount, int lastRejectedCount,
            Map<String, Integer> rejectionCounts, boolean refreshRunning) {
        this(lastAttemptAt, lastSuccessAt, lastErrorCode, lastAttemptStatus, lastDiscovered, lastAccepted,
                lastProviderRequests, lastFeedRequests, lastDuplicateCount, lastRejectedCount,
                rejectionCounts, refreshRunning, null);
    }
    public SocialNewsRefreshStatus {
        rejectionCounts = rejectionCounts == null ? Map.of() : Map.copyOf(rejectionCounts);
    }

}
