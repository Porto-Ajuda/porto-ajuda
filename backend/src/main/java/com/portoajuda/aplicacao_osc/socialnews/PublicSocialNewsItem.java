package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;

public record PublicSocialNewsItem(String title, String summary, String sourceUrl, String sourceName,
        Instant publishedAt, String municipality, String causeId, String causeLabel, String imageUrl,
        boolean referenceOnly, String geographicScope, String stateCode, String imageAuthor, String imageCredit,
        String imageCaption) {
    public static PublicSocialNewsItem from(SocialNewsArticle article) {
        String scope = article.geographicScope();
        String state = article.stateCode();
        if (scope == null && SocialNewsTaxonomy.municipalityLabel(article.municipality()) != null) {
            scope = SocialNewsGeographicScope.REGIONAL.name();
            state = "SP";
        }
        if (SocialNewsGeographicScope.REGIONAL.name().equals(scope) && state == null) state = "SP";
        return new PublicSocialNewsItem(article.headline(), article.summary(), article.canonicalUrl(),
                article.sourceName(), article.publishedAt(), article.municipality(), article.causeId(),
                SocialNewsTaxonomy.causeLabel(article.causeId()), article.imageUrl(), article.isReferenceOnly(),
                scope, state, article.imageAuthor(), article.imageCredit(), article.imageCaption());
    }
}
