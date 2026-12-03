package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.function.Consumer;

public interface SocialNewsDiscoveryProvider {
    SocialNewsDiscoveryResult discover(Instant now, int maximumCandidates);
    default SocialNewsDiscoveryResult discover(Instant now, int maximumCandidates, long deadlineNanos,
            Consumer<FeedProgress> progress) {
        return discover(now, maximumCandidates);
    }
    boolean isReady();

    record FeedProgress(int configured, int processed, int succeeded, int failed, int items) {}
}
