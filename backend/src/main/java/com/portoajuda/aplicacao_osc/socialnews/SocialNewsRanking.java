package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Duration;
import java.time.Instant;

/** Ranking points apply only after an article meets mandatory publication eligibility. */
public final class SocialNewsRanking {
    private SocialNewsRanking() {}

    public static int recencyPoints(Instant publishedAt, Instant now, int maximumAgeDays) {
        if (publishedAt == null || now == null || maximumAgeDays < 1) return 0;
        long ageSeconds = Duration.between(publishedAt, now).getSeconds();
        long windowSeconds = Duration.ofDays(maximumAgeDays).getSeconds();
        if (ageSeconds < 0 || ageSeconds >= windowSeconds) return 0;
        return (int) Math.round(30.0 * (1.0 - (double) ageSeconds / windowSeconds));
    }

    public static int total(int social, Instant publishedAt, Instant now, int maximumAgeDays,
            SocialNewsGeographicScope scope) {
        return social + recencyPoints(publishedAt, now, maximumAgeDays)
                + (scope == null ? 0 : scope.rankingPoints());
    }
}
