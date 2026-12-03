package com.portoajuda.aplicacao_osc.socialnews;

import java.time.Instant;
import java.util.List;

/** One chronological slice of the public article history. snapshotAt fences out later inserts. */
public record SocialNewsPublicPage(List<PublicSocialNewsItem> items, int page, int size,
        long totalElements, int totalPages, boolean hasNext, boolean hasPrevious, Instant snapshotAt) {
    public SocialNewsPublicPage {
        items = List.copyOf(items == null ? List.of() : items);
    }
}
