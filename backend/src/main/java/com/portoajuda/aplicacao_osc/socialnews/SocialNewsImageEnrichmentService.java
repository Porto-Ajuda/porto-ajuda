package com.portoajuda.aplicacao_osc.socialnews;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Read-only preview of image candidates for already published articles. It never writes or changes status. */
@Service
public class SocialNewsImageEnrichmentService {
    private final SocialNewsRepository repository;
    private final SafeNewsArticleFetcher fetcher;
    private final SocialNewsSourcePolicy sourcePolicy;
    private final boolean nonCommercialReuseConfirmed;

    public SocialNewsImageEnrichmentService(SocialNewsRepository repository, SafeNewsArticleFetcher fetcher,
            SocialNewsSourcePolicy sourcePolicy,
            @Value("${app.social-news.non-commercial-reuse-confirmed:false}") boolean nonCommercialReuseConfirmed) {
        this.repository = repository;
        this.fetcher = fetcher;
        this.sourcePolicy = sourcePolicy;
        this.nonCommercialReuseConfirmed = nonCommercialReuseConfirmed;
    }

    public Preview previewPublished(int maximumArticles) {
        List<SocialNewsArticle> articles = repository.publishedImageEnrichmentCandidates(maximumArticles);
        List<ArticlePreview> results = new ArrayList<>();
        for (SocialNewsArticle article : articles) {
            try {
                ArticlePageMetadata page = fetcher.fetch(article.canonicalUrl());
                List<ImagePreview> images = page.imageCandidates().stream().map(candidate -> {
                    var permission = sourcePolicy.authorizeArticleImage(
                            java.net.URI.create(article.canonicalUrl()).getHost(), candidate, nonCommercialReuseConfirmed);
                    SafeNewsArticleFetcher.ImageProbeResult probe = permission.authorized()
                            ? fetcher.probeImage(article.canonicalUrl(), candidate) : null;
                    return new ImagePreview(candidate.url(), candidate.author(), candidate.credit(), candidate.caption(),
                            candidate.extractionSource(), permission.authorized(), permission.evidence(),
                            probe == null ? null : probe.available(), probe == null ? null : probe.contentType(),
                            probe == null ? null : probe.reasonCode());
                }).toList();
                results.add(new ArticlePreview(article.id(), article.canonicalUrl(), article.status(), images, null,
                        images.isEmpty() ? "NO_IMAGE_METADATA_FOUND" : "IMAGE_METADATA_FOUND"));
            } catch (SafeNewsArticleFetcher.SourceFetchFailure failure) {
                results.add(new ArticlePreview(article.id(), article.canonicalUrl(), article.status(), List.of(), failure.code(), "ARTICLE_FETCH_FAILED"));
            }
        }
        return new Preview(results.size(), results.stream().mapToInt(a -> a.images().size()).sum(),
                results.stream().flatMap(a -> a.images().stream()).filter(ImagePreview::authorized).count(),
                results.stream().flatMap(a -> a.images().stream()).filter(image -> Boolean.TRUE.equals(image.available())).count(),
                List.copyOf(results));
    }

    /** Explicit post-approval operation; re-fetches and rechecks rights before the image-only compare-and-set. */
    public ApplyResult applyReviewedPreview(Preview reviewed) {
        if (reviewed == null) throw new IllegalArgumentException("IMAGE_PREVIEW_REQUIRED");
        java.util.Map<Long, ArticlePreview> approved = new java.util.HashMap<>();
        reviewed.articles().stream()
                .filter(article -> "PUBLISHED".equals(article.status()))
                .filter(article -> article.images().stream().anyMatch(image -> image.authorized()
                        && Boolean.TRUE.equals(image.available())))
                .forEach(article -> approved.put(article.articleId(), article));
        int updated = 0, skipped = 0;
        for (SocialNewsArticle article : repository.publishedImageEnrichmentCandidates(10)) {
            ArticlePreview reviewedArticle = approved.get(article.id());
            if (reviewedArticle == null || !article.canonicalUrl().equals(reviewedArticle.canonicalUrl())) {
                skipped++;
                continue;
            }
            try {
                ArticlePageMetadata page = fetcher.fetch(article.canonicalUrl());
                boolean saved = false;
                for (SocialNewsImageCandidate candidate : page.imageCandidates()) {
                    var permission = sourcePolicy.authorizeArticleImage(
                            java.net.URI.create(article.canonicalUrl()).getHost(), candidate, nonCommercialReuseConfirmed);
                    boolean matchesReviewedCandidate = permission.authorized() && reviewedArticle.images().stream()
                            .anyMatch(image -> image.authorized() && Boolean.TRUE.equals(image.available())
                                    && java.util.Objects.equals(image.url(), permission.imageUrl())
                                    && java.util.Objects.equals(image.author(), candidate.author())
                                    && java.util.Objects.equals(image.credit(), candidate.credit())
                                    && java.util.Objects.equals(image.caption(), candidate.caption())
                                    && java.util.Objects.equals(image.extractionSource(), candidate.extractionSource())
                                    && java.util.Objects.equals(image.authorizationEvidenceOrRejection(), permission.evidence()));
                    if (!matchesReviewedCandidate) continue;
                    saved = repository.updatePublishedImageMetadata(article.id(), permission.imageUrl(), candidate.author(),
                            candidate.credit(), candidate.caption(), permission.evidence());
                    if (saved) break;
                }
                if (saved) updated++; else skipped++;
            } catch (SafeNewsArticleFetcher.SourceFetchFailure failure) { skipped++; }
        }
        return new ApplyResult(updated, skipped);
    }

    public record Preview(int articlesInspected, int imagesIdentified, long imagesAuthorized, long imagesAvailable,
            List<ArticlePreview> articles) { public Preview { articles = List.copyOf(articles); } }
    public record ApplyResult(int updated, int skipped) {}
    public record ArticlePreview(long articleId, String canonicalUrl, String status, List<ImagePreview> images,
            String fetchFailure, String extractionStatus) { public ArticlePreview { images = List.copyOf(images); } }
    public record ImagePreview(String url, String author, String credit, String caption, String extractionSource,
            boolean authorized, String authorizationEvidenceOrRejection, Boolean available, String contentType,
            String availabilityFailure) {}
}
