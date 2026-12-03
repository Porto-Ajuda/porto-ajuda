package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.List;

/** Immutable publisher-provided RSS/Atom fields. The item's link is never fetched by the app. */
public record SocialNewsFeedItem(String sourceUrl, String sourceName, String headline,
        String excerpt, Instant publishedAt, String publisherAuthor, List<SocialNewsImageCandidate> imageCandidates) {
    public SocialNewsFeedItem {
        imageCandidates = imageCandidates == null ? List.of() : List.copyOf(imageCandidates);
    }
    public SocialNewsFeedItem(String sourceUrl, String sourceName, String headline,
            String excerpt, Instant publishedAt, String publisherAuthor) {
        this(sourceUrl, sourceName, headline, excerpt, publishedAt, publisherAuthor, List.of());
    }
    public SocialNewsFeedItem(String sourceUrl, String sourceName, String headline, String excerpt, Instant publishedAt) {
        this(sourceUrl, sourceName, headline, excerpt, publishedAt, null, List.of());
    }
}
