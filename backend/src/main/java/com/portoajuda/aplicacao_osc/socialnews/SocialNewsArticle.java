package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;

public record SocialNewsArticle(
        long id,
        String canonicalUrl,
        String contentHash,
        String headline,
        String summary,
        String sourceName,
        Instant publishedAt,
        Instant expiresAt,
        String municipality,
        String causeId,
        int relevanceScore,
        String classificationJustification,
        String geographicEvidence,
        String status,
        String moderationReason,
        Instant verifiedAt,
        String imageUrl,
        String publicationMode,
        String submissionMethod,
        String sourceClass,
        String geographicScope,
        String stateCode,
        Integer socialRelevanceScore,
        String imageAuthor,
        String imageCredit,
        String imageCaption,
        String imageAuthorizationEvidence) {
    /** Compatibility constructor for existing article fixtures and legacy callers. */
    public SocialNewsArticle(long id, String canonicalUrl, String contentHash, String headline, String summary,
            String sourceName, Instant publishedAt, Instant expiresAt, String municipality, String causeId,
            int relevanceScore, String classificationJustification, String geographicEvidence, String status,
            String moderationReason, Instant verifiedAt, String imageUrl) {
        this(id, canonicalUrl, contentHash, headline, summary, sourceName, publishedAt, expiresAt, municipality,
                causeId, relevanceScore, classificationJustification, geographicEvidence, status, moderationReason,
                verifiedAt, imageUrl, null, null, null, municipality == null ? "NATIONAL" : "REGIONAL", null, null,
                null, null, null, null);
    }

    public SocialNewsArticle(long id, String canonicalUrl, String contentHash, String headline, String summary,
            String sourceName, Instant publishedAt, Instant expiresAt, String municipality, String causeId,
            int relevanceScore, String classificationJustification, String geographicEvidence, String status,
            String moderationReason, Instant verifiedAt, String imageUrl, String publicationMode,
            String submissionMethod, String sourceClass) {
        this(id, canonicalUrl, contentHash, headline, summary, sourceName, publishedAt, expiresAt, municipality,
                causeId, relevanceScore, classificationJustification, geographicEvidence, status, moderationReason,
                verifiedAt, imageUrl, publicationMode, submissionMethod, sourceClass,
                municipality == null ? "NATIONAL" : "REGIONAL", null, null, null, null, null, null);
    }

    /** Compatibility with the pre-attribution record constructor used by current callers and fixtures. */
    public SocialNewsArticle(long id, String canonicalUrl, String contentHash, String headline, String summary,
            String sourceName, Instant publishedAt, Instant expiresAt, String municipality, String causeId,
            int relevanceScore, String classificationJustification, String geographicEvidence, String status,
            String moderationReason, Instant verifiedAt, String imageUrl, String publicationMode,
            String submissionMethod, String sourceClass, String geographicScope, String stateCode,
            Integer socialRelevanceScore) {
        this(id, canonicalUrl, contentHash, headline, summary, sourceName, publishedAt, expiresAt, municipality,
                causeId, relevanceScore, classificationJustification, geographicEvidence, status, moderationReason,
                verifiedAt, imageUrl, publicationMode, submissionMethod, sourceClass, geographicScope, stateCode,
                socialRelevanceScore, null, null, null, null);
    }

    public boolean isReferenceOnly() { return "REFERENCE_ONLY".equals(publicationMode); }
}
