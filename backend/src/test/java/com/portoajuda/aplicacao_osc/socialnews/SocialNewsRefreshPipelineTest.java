package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

class SocialNewsRefreshPipelineTest {
    private static final Instant NOW = Instant.parse("2026-11-29T12:00:00Z");
    private static final String FEED_URL = "https://agenciabrasil.ebc.com.br/rss/geral/feed.xml";

    @Test void persistsApprovedRssArticleWithoutGeminiCredentialsOrRequests() {
        String excerpt = "A Prefeitura de Santos promove campanha de arrecadação de alimentos para famílias da comunidade. Moradores podem participar e entregar alimentos nos pontos de coleta.";
        String itemUrl = "https://agenciabrasil.ebc.com.br/noticia/2026-11/campanha-solidaria-santos";
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/"><channel><title>Agência Brasil</title>
                <item><title>Campanha de alimentos beneficia famílias em Santos</title><link>%s</link>
                <pubDate>Sun, 29 Nov 2026 11:00:00 +0000</pubDate><dc:creator>Repórter EBC</dc:creator>
                <description><![CDATA[<p>%s</p>]]></description></item></channel></rss>
                """.formatted(itemUrl, excerpt);

        SocialNewsSourcePolicy sourcePolicy = new SocialNewsSourcePolicy();
        SocialNewsRssParser rssParser = new SocialNewsRssParser(sourcePolicy);
        SafeSocialNewsFeedFetcher feedFetcher = mock(SafeSocialNewsFeedFetcher.class);
        when(feedFetcher.fetch(FEED_URL)).thenReturn(new SafeSocialNewsFeedFetcher.FetchedFeed(
                FEED_URL, "application/rss+xml", xml.getBytes(StandardCharsets.UTF_8)));
        var classifier = new DeterministicSocialNewsClassifier(sourcePolicy);
        var provider = new SocialNewsRssDiscoveryProvider(FEED_URL, 6, 100, true,
                feedFetcher, rssParser, sourcePolicy, classifier);
        assertTrue(provider.isReady());

        SocialNewsRepository repository = mock(SocialNewsRepository.class);
        ObjectProvider<SocialNewsDiscoveryProvider> providers = mock(ObjectProvider.class);
        SafeNewsArticleFetcher articleFetcher = mock(SafeNewsArticleFetcher.class);
        var validator = new SocialNewsArticleValidator(sourcePolicy, 30, 7);
        when(providers.getIfAvailable()).thenReturn(provider);
        when(repository.tryAcquireRefreshLease(any(UUID.class), any(Instant.class), any(Instant.class), anyBoolean(), any(LocalDate.class), eq(2))).thenReturn(true);
        when(repository.knownArticles(any())).thenReturn(new ArrayList<>());
        when(repository.insert(any())).thenReturn(true);
        when(articleFetcher.fetch(itemUrl)).thenReturn(new ArticlePageMetadata(
                "Campanha de alimentos beneficia famílias em Santos", "", List.of(NOW.minusSeconds(3600).toString()), excerpt));
        var service = new SocialNewsRefreshService(repository, providers, articleFetcher, validator,
                Clock.fixed(NOW, ZoneOffset.UTC), true, false, 150, 25, 7, 1, 2, 300_000, "0 0 6,18 * * *");

        assertEquals(SocialNewsRefreshService.RefreshResult.SUCCEEDED, service.refresh(false));
        var saved = org.mockito.ArgumentCaptor.forClass(SocialNewsArticleValidator.ValidatedArticle.class);
        verify(repository).insert(saved.capture());
        assertEquals(itemUrl, saved.getValue().canonicalUrl());
        assertEquals("Santos", saved.getValue().municipality());
        assertEquals("alimentacao", saved.getValue().causeId());
        assertEquals(excerpt, saved.getValue().summary());
        assertTrue(saved.getValue().socialRelevanceScore() >= 30);
        assertTrue(saved.getValue().relevanceScore() <= 100);
        verify(repository).finishRefresh(any(UUID.class), eq(NOW), eq(true), eq(false), isNull(),
                eq(1), eq(1), eq(0), eq(1), anyMap());
    }
}
