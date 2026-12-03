package com.portoajuda.aplicacao_osc.socialnews;

import java.util.List;
import java.util.Map;

public record SocialNewsDiscoveryResult(List<SocialNewsCandidate> candidates, int feedRequests,
        int providerRequests, boolean partial, Map<String, Integer> rejectionCounts) {
    public SocialNewsDiscoveryResult {
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
        rejectionCounts = rejectionCounts == null ? Map.of() : Map.copyOf(rejectionCounts);
        if (feedRequests < 0 || providerRequests < 0) throw new IllegalArgumentException("Contadores inválidos.");
    }
}
