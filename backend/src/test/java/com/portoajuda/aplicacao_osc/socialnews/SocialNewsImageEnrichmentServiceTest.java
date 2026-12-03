package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SocialNewsImageEnrichmentServiceTest {
    private static final String URL = "https://agenciabrasil.ebc.com.br/noticia/123";
    private static final String IMAGE = "https://agenciabrasil.ebc.com.br/sites/default/files/image.jpg";

    @Test void dryRunUsesPublishedUnenrichedRowsAndNeverWritesOrChangesModeration() {
        SocialNewsRepository repository = mock(SocialNewsRepository.class);
        SafeNewsArticleFetcher fetcher = mock(SafeNewsArticleFetcher.class);
        var policy = new SocialNewsSourcePolicy();
        var article = publishedArticle();
        when(repository.publishedImageEnrichmentCandidates(10)).thenReturn(List.of(article));
        when(fetcher.fetch(URL)).thenReturn(page());
        when(fetcher.probeImage(URL, page().imageCandidates().getFirst()))
                .thenReturn(new SafeNewsArticleFetcher.ImageProbeResult(true, "image/jpeg", 2048, null));
        var service = new SocialNewsImageEnrichmentService(repository, fetcher, policy, true);

        var preview = service.previewPublished(10);

        assertEquals(1, preview.articlesInspected());
        assertEquals(2, preview.imagesIdentified());
        assertEquals(1, preview.imagesAuthorized());
        assertEquals(1, preview.imagesAvailable());
        assertTrue(preview.articles().getFirst().images().stream().anyMatch(image -> image.authorized()
                && IMAGE.equals(image.url()) && image.authorizationEvidenceOrRejection().contains("não comercial")));
        assertTrue(preview.articles().getFirst().images().stream().anyMatch(image -> !image.authorized()
                && image.authorizationEvidenceOrRejection().equals("IMAGE_ATTRIBUTION_MISSING")));
        verify(repository, never()).updatePublishedImageMetadata(anyLong(), anyString(), any(), any(), any(), any());
        verify(repository, never()).changeStatus(anyLong(), anyString(), anyString());
    }

    @Test void reviewedApplyRefetchesAndUpdatesOnlyTheStillPublishedImageFields() {
        SocialNewsRepository repository = mock(SocialNewsRepository.class);
        SafeNewsArticleFetcher fetcher = mock(SafeNewsArticleFetcher.class);
        var policy = new SocialNewsSourcePolicy();
        var article = publishedArticle();
        when(repository.publishedImageEnrichmentCandidates(10)).thenReturn(List.of(article));
        when(fetcher.fetch(URL)).thenReturn(page());
        when(fetcher.probeImage(URL, page().imageCandidates().getFirst()))
                .thenReturn(new SafeNewsArticleFetcher.ImageProbeResult(true, "image/jpeg", 2048, null));
        when(repository.updatePublishedImageMetadata(eq(41L), eq(IMAGE), any(), any(), any(), any())).thenReturn(true);
        var service = new SocialNewsImageEnrichmentService(repository, fetcher, policy, true);
        var preview = service.previewPublished(10);

        var applied = service.applyReviewedPreview(preview);

        assertEquals(new SocialNewsImageEnrichmentService.ApplyResult(1, 0), applied);
        verify(repository).updatePublishedImageMetadata(eq(41L), eq(IMAGE), eq("Ana Silva/Agência Brasil"),
                eq("Ana Silva/Agência Brasil"), eq("Ação comunitária"), contains("agenciabrasil.ebc.com.br/sobre"));
        verify(repository, never()).changeStatus(anyLong(), anyString(), anyString());
    }

    @Test void reviewedApplySkipsWhenPhotographicAttributionChangesAfterPreview() {
        SocialNewsRepository repository = mock(SocialNewsRepository.class);
        SafeNewsArticleFetcher fetcher = mock(SafeNewsArticleFetcher.class);
        var policy = new SocialNewsSourcePolicy();
        var article = publishedArticle();
        when(repository.publishedImageEnrichmentCandidates(10)).thenReturn(List.of(article));
        var changedPage = new ArticlePageMetadata("Projeto social", "", List.of(), "", List.of(), List.of(
                new SocialNewsImageCandidate(IMAGE, "Outra pessoa/Agência Brasil", "Outra pessoa/Agência Brasil",
                        "Ação comunitária", "article-figure")));
        when(fetcher.fetch(URL)).thenReturn(page(), changedPage);
        when(fetcher.probeImage(URL, page().imageCandidates().getFirst()))
                .thenReturn(new SafeNewsArticleFetcher.ImageProbeResult(true, "image/jpeg", 2048, null));
        var service = new SocialNewsImageEnrichmentService(repository, fetcher, policy, true);
        var reviewed = service.previewPublished(10);

        var applied = service.applyReviewedPreview(reviewed);

        assertEquals(new SocialNewsImageEnrichmentService.ApplyResult(0, 1), applied);
        verify(repository, never()).updatePublishedImageMetadata(anyLong(), anyString(), any(), any(), any(), any());
    }

    private static SocialNewsArticle publishedArticle() {
        Instant now = Instant.parse("2026-11-30T12:00:00Z");
        return new SocialNewsArticle(41, URL, "a".repeat(64), "Projeto social", "Descrição factual",
                "Agência Brasil", now, now.plusSeconds(604800), "Santos", "educacao", 80,
                "Classificação determinística validada pela publicação.", "Projeto atende Santos e famílias.",
                "PUBLISHED", null, now, null, "LICENSED_REPRODUCTION", "RSS_ATOM", "LICENSED_JOURNALISTIC",
                "REGIONAL", "SP", 40);
    }

    private static ArticlePageMetadata page() {
        return new ArticlePageMetadata("Projeto social", "", List.of(), "", List.of(), List.of(
                new SocialNewsImageCandidate(IMAGE, "Ana Silva/Agência Brasil", "Ana Silva/Agência Brasil", "Ação comunitária", "article-figure"),
                new SocialNewsImageCandidate("https://agenciabrasil.ebc.com.br/sites/default/files/unknown.jpg", null, null, null)));
    }
}
