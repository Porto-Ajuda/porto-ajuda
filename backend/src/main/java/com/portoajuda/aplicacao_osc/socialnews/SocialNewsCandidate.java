package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.List;

public record SocialNewsCandidate(
        String sourceUrl,
        String sourceName,
        String headline,
        Instant publishedAt,
        String sourceExcerpt,
        String summary,
        String municipality,
        String causeId,
        int relevanceScore,
        String classificationJustification,
        String geographicEvidence,
        String geographicScope,
        String stateCode,
        int socialRelevanceScore,
        List<SocialNewsImageCandidate> imageCandidates) {

    public SocialNewsCandidate {
        imageCandidates = imageCandidates == null ? List.of() : List.copyOf(imageCandidates);
    }

    public SocialNewsCandidate(String sourceUrl, String sourceName, String headline, Instant publishedAt,
            String sourceExcerpt, String summary, String municipality, String causeId, int relevanceScore,
            String classificationJustification, String geographicEvidence, String geographicScope,
            String stateCode, int socialRelevanceScore) {
        this(sourceUrl, sourceName, headline, publishedAt, sourceExcerpt, summary, municipality, causeId,
                relevanceScore, classificationJustification, geographicEvidence, geographicScope, stateCode,
                socialRelevanceScore, List.of());
    }

    public SocialNewsCandidate(String sourceUrl, String sourceName, String headline, Instant publishedAt,
            String sourceExcerpt, String summary, String municipality, String causeId, int relevanceScore,
            String classificationJustification, String geographicEvidence) {
        this(sourceUrl, sourceName, headline, publishedAt, sourceExcerpt, summary, municipality, causeId,
                relevanceScore, classificationJustification, geographicEvidence,
                municipality == null || municipality.isBlank() ? "NATIONAL" : "REGIONAL",
                municipality == null || municipality.isBlank() ? null : "SP",
                Math.min(50, relevanceScore), List.of());
    }
}
