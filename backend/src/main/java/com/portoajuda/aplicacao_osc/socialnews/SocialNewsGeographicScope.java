package com.portoajuda.aplicacao_osc.socialnews;

/** Geographic priority for nationwide social news; location ranks candidates but does not itself qualify them. */
public enum SocialNewsGeographicScope {
    REGIONAL(20), STATE(15), NATIONAL(10);

    private final int rankingPoints;
    SocialNewsGeographicScope(int rankingPoints) { this.rankingPoints = rankingPoints; }
    public int rankingPoints() { return rankingPoints; }

    public static SocialNewsGeographicScope parse(String value) {
        if (value == null || value.isBlank()) return null;
        try { return valueOf(value.strip().toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException invalid) { return null; }
    }
}
