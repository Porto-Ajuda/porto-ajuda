package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SocialNewsRankingTest {
    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");

    @Test void recencyFallsProgressivelyAcrossTheSevenDayWindow() {
        int day0 = SocialNewsRanking.recencyPoints(NOW, NOW, 7);
        int day1 = SocialNewsRanking.recencyPoints(NOW.minusSeconds(86_400), NOW, 7);
        int day3 = SocialNewsRanking.recencyPoints(NOW.minusSeconds(3 * 86_400L), NOW, 7);
        int day6 = SocialNewsRanking.recencyPoints(NOW.minusSeconds(6 * 86_400L), NOW, 7);
        int day7 = SocialNewsRanking.recencyPoints(NOW.minusSeconds(7 * 86_400L), NOW, 7);
        assertTrue(day0 > day1 && day1 > day3 && day3 > day6);
        assertEquals(0, day7);
    }

    @Test void geographicPointsOnlyChangeOrderingAndNeverCreateEligibility() {
        int national = SocialNewsRanking.total(30, NOW.minusSeconds(6 * 86_400L), NOW, 7, SocialNewsGeographicScope.NATIONAL);
        int state = SocialNewsRanking.total(30, NOW.minusSeconds(6 * 86_400L), NOW, 7, SocialNewsGeographicScope.STATE);
        int regional = SocialNewsRanking.total(30, NOW.minusSeconds(6 * 86_400L), NOW, 7, SocialNewsGeographicScope.REGIONAL);
        assertTrue(national < state && state < regional);
        assertEquals(44, national);
    }
}
