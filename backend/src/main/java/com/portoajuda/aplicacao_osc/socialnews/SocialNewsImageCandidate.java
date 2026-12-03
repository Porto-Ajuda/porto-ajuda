package com.portoajuda.aplicacao_osc.socialnews;

/** Publisher-provided image metadata. It is not authorized for reuse until source policy verifies it. */
public record SocialNewsImageCandidate(String url, String author, String credit, String caption, String extractionSource) {
    public SocialNewsImageCandidate(String url, String author, String credit, String caption) {
        this(url, author, credit, caption, "unspecified");
    }
}
