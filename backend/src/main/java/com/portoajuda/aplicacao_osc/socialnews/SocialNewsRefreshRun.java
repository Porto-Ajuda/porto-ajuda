package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record SocialNewsRefreshRun(UUID runId, String trigger, String status, Instant startedAt,
        Instant finishedAt, int discovered, int accepted, int providerRequests, int feedRequests, int duplicateCount,
        int rejectedCount, String errorCode, Map<String, Integer> rejectionCounts) {
    public SocialNewsRefreshRun {
        rejectionCounts = rejectionCounts == null ? Map.of() : Map.copyOf(rejectionCounts);
    }
}
