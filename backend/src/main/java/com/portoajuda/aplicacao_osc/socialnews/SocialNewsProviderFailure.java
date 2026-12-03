package com.portoajuda.aplicacao_osc.socialnews;

import java.util.Map;

public final class SocialNewsProviderFailure extends RuntimeException {
    private final String code;
    private final int providerRequests;
    private final int feedRequests;
    private final Map<String, Integer> rejectionCounts;

    public SocialNewsProviderFailure(String code, int providerRequests) {
        this(code, providerRequests, 0, Map.of());
    }

    public SocialNewsProviderFailure(String code, int providerRequests, int feedRequests,
            Map<String, Integer> rejectionCounts) {
        super(code);
        this.code = code;
        this.providerRequests = Math.max(0, providerRequests);
        this.feedRequests = Math.max(0, feedRequests);
        this.rejectionCounts = rejectionCounts == null ? Map.of() : Map.copyOf(rejectionCounts);
    }

    public String code() { return code; }
    public int providerRequests() { return providerRequests; }
    public int feedRequests() { return feedRequests; }
    public Map<String, Integer> rejectionCounts() { return rejectionCounts; }
}
