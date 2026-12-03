package com.portoajuda.aplicacao_osc.socialnews;

import java.util.List;
import java.util.Map;
import java.time.Instant;

/** Editorial classification contract; implementations must not invent facts or publication data. */
public interface SocialNewsEditorialClassifier {
    ClassificationResult classify(List<SocialNewsFeedItem> items, Instant referenceTime, int maximumCandidates);

    record ClassificationResult(List<SocialNewsCandidate> candidates, Map<String, Integer> rejectionCounts) {
        public ClassificationResult {
            candidates = candidates == null ? List.of() : List.copyOf(candidates);
            rejectionCounts = rejectionCounts == null ? Map.of() : Map.copyOf(rejectionCounts);
        }
    }
}
