package com.portoajuda.aplicacao_osc.socialnews;

import java.util.List;

public record ArticlePageMetadata(String title, String description, List<String> publicationDates, String visibleText,
        List<String> displayedPublicationDates, List<SocialNewsImageCandidate> imageCandidates) {
    public ArticlePageMetadata {
        publicationDates = publicationDates == null ? List.of() : List.copyOf(publicationDates);
        visibleText = visibleText == null ? "" : visibleText;
        displayedPublicationDates = displayedPublicationDates == null ? List.of() : List.copyOf(displayedPublicationDates);
        imageCandidates = imageCandidates == null ? List.of() : List.copyOf(imageCandidates);
    }
    public ArticlePageMetadata(String title, String description, List<String> publicationDates, String visibleText) {
        this(title, description, publicationDates, visibleText, List.of(), List.of());
    }
    public ArticlePageMetadata(String title, String description, List<String> publicationDates, String visibleText,
            List<String> displayedPublicationDates) {
        this(title, description, publicationDates, visibleText, displayedPublicationDates, List.of());
    }
}
