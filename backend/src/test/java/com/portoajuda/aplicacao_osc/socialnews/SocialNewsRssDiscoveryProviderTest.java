package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SocialNewsRssDiscoveryProviderTest {
    @Test void requestsAuthorizedFeedsWithAtMostFourConcurrentTasksAndIsolatesFailures() {
        Instant now = Instant.parse("2026-11-29T20:00:00Z");
        List<String> feeds = List.of(
                "https://agenciabrasil.ebc.com.br/rss/geral/feed.xml",
                "https://agenciabrasil.ebc.com.br/rss/educacao/feed.xml",
                "https://www.camara.leg.br/noticias/rss/dinamico/SAUDE",
                "https://www.camara.leg.br/noticias/rss/dinamico/DIREITOS-HUMANOS");
        SocialNewsSourcePolicy policy = new SocialNewsSourcePolicy();
        SafeSocialNewsFeedFetcher fetcher = mock(SafeSocialNewsFeedFetcher.class);
        AtomicInteger active = new AtomicInteger(), maximum = new AtomicInteger();
        CountDownLatch allStarted = new CountDownLatch(4);
        for (String feed : feeds) when(fetcher.fetch(feed)).thenAnswer(call -> {
            int nowActive = active.incrementAndGet(); maximum.accumulateAndGet(nowActive, Math::max); allStarted.countDown();
            try {
                assertTrue(allStarted.await(2, TimeUnit.SECONDS));
                if (feed.endsWith("DIREITOS-HUMANOS")) throw new SafeSocialNewsFeedFetcher.FeedFetchFailure("FEED_HTTP_STATUS");
                return new SafeSocialNewsFeedFetcher.FetchedFeed(feed, "application/rss+xml",
                        "<rss version='2.0'><channel></channel></rss>".getBytes(StandardCharsets.UTF_8));
            } finally { active.decrementAndGet(); }
        });
        var provider = new SocialNewsRssDiscoveryProvider(String.join(",", feeds), 4, 100, true,
                fetcher, new SocialNewsRssParser(policy), policy, new DeterministicSocialNewsClassifier(policy));

        var result = provider.discover(now, 150);

        assertEquals(4, result.feedRequests());
        assertTrue(result.partial());
        assertEquals(1, result.rejectionCounts().get("METRIC__AGENCIA_CAMARA__FEEDS_FAILED"));
        assertEquals(4, maximum.get());
    }
    @Test void classifiesBeforeApplyingCandidateLimitSoIrrelevantBreakingItemsDoNotStarveSocialNews() {
        Instant now = Instant.parse("2026-11-29T20:00:00Z");
        StringBuilder xml = new StringBuilder("<rss version='2.0'><channel><title>Agência Brasil</title>");
        for (int i = 0; i < 22; i++) {
            xml.append("<item><title>Mercado registra variação diária número ").append(i)
                    .append("</title><link>https://agenciabrasil.ebc.com.br/geral/noticia/mercado-").append(i)
                    .append("</link><pubDate>Sun, 29 Nov 2026 16:00:00 -0300</pubDate><description>Investidores avaliam cotações e dados do pregão.</description></item>");
        }
        for (int i = 0; i < 3; i++) {
            xml.append("<item><title>Campanha de alimentos beneficia famílias em Santos ").append(i)
                    .append("</title><link>https://agenciabrasil.ebc.com.br/geral/noticia/campanha-").append(i)
                    .append("</link><pubDate>Sun, 29 Nov 2026 15:00:00 -0300</pubDate><description>Campanha de arrecadação de alimentos em Santos oferece atendimento gratuito a famílias da comunidade local.</description></item>");
        }
        SocialNewsSourcePolicy policy = new SocialNewsSourcePolicy();
        SafeSocialNewsFeedFetcher fetcher = mock(SafeSocialNewsFeedFetcher.class);
        String feedUrl = "https://agenciabrasil.ebc.com.br/rss/geral/feed.xml";
        when(fetcher.fetch(feedUrl)).thenReturn(new SafeSocialNewsFeedFetcher.FetchedFeed(feedUrl,
                "application/rss+xml", xml.append("</channel></rss>").toString().getBytes(StandardCharsets.UTF_8)));
        var provider = new SocialNewsRssDiscoveryProvider(feedUrl, 6, 100, true, fetcher,
                new SocialNewsRssParser(policy), policy, new DeterministicSocialNewsClassifier(policy));

        var result = provider.discover(now, 150);
        assertEquals(3, result.candidates().size());
        assertEquals(22, result.rejectionCounts().get("SOCIAL_RELEVANCE_NOT_CONFIRMED"));
        assertTrue(result.candidates().stream().allMatch(candidate -> "REGIONAL".equals(candidate.geographicScope())));
    }

    @Test void capsAt150AnalysesAndInterleavesApprovedPublishersFairly() {
        Instant now = Instant.parse("2026-11-29T20:00:00Z");
        String agencyFeed = "https://agenciabrasil.ebc.com.br/rss/geral/feed.xml";
        String cameraFeed = "https://www.camara.leg.br/noticias/rss/dinamico/SAUDE";
        String agencyXml = feedItems("agenciabrasil.ebc.com.br", "agency", 200);
        String cameraXml = feedItems("www.camara.leg.br", "camera", 200);
        SocialNewsSourcePolicy policy = new SocialNewsSourcePolicy();
        SafeSocialNewsFeedFetcher fetcher = mock(SafeSocialNewsFeedFetcher.class);
        when(fetcher.fetch(agencyFeed)).thenReturn(new SafeSocialNewsFeedFetcher.FetchedFeed(
                agencyFeed, "application/rss+xml", agencyXml.getBytes(StandardCharsets.UTF_8)));
        when(fetcher.fetch(cameraFeed)).thenReturn(new SafeSocialNewsFeedFetcher.FetchedFeed(
                cameraFeed, "application/rss+xml", cameraXml.getBytes(StandardCharsets.UTF_8)));
        var provider = new SocialNewsRssDiscoveryProvider(agencyFeed + "," + cameraFeed, 2, 300, true,
                fetcher, new SocialNewsRssParser(policy), policy, new DeterministicSocialNewsClassifier(policy));

        var result = provider.discover(now, 150);

        assertEquals(150, result.rejectionCounts().get("METRIC__AGENCIA_BRASIL__CANDIDATES_ANALYZED")
                + result.rejectionCounts().get("METRIC__AGENCIA_CAMARA__CANDIDATES_ANALYZED"));
        assertEquals(75, result.rejectionCounts().get("METRIC__AGENCIA_BRASIL__CANDIDATES_ANALYZED"));
        assertEquals(75, result.rejectionCounts().get("METRIC__AGENCIA_CAMARA__CANDIDATES_ANALYZED"));
        assertTrue(result.candidates().size() <= 150);
    }

    @Test void anUnapprovedConfiguredFeedIsSkippedWithoutBlockingOtherVerifiedSources() {
        Instant now = Instant.parse("2026-11-29T20:00:00Z");
        String approved = "https://www.camara.leg.br/noticias/rss/dinamico/SAUDE";
        SocialNewsSourcePolicy policy = new SocialNewsSourcePolicy("unapproved.example");
        SafeSocialNewsFeedFetcher fetcher = mock(SafeSocialNewsFeedFetcher.class);
        when(fetcher.fetch(approved)).thenReturn(new SafeSocialNewsFeedFetcher.FetchedFeed(approved,
                "application/rss+xml", "<rss version='2.0'><channel><item><title>Plantão de agenda</title><link>https://www.camara.leg.br/noticias/agenda/1</link><pubDate>Sun, 29 Nov 2026 16:00:00 -0300</pubDate><description>Atualização de agenda parlamentar e reunião administrativa.</description></item></channel></rss>"
                        .getBytes(StandardCharsets.UTF_8)));
        var provider = new SocialNewsRssDiscoveryProvider(approved + ",https://unapproved.example/feed.xml",
                2, 100, true, fetcher, new SocialNewsRssParser(policy), policy,
                new DeterministicSocialNewsClassifier(policy));

        assertTrue(provider.isReady());
        var result = provider.discover(now, 150);
        assertEquals(1, result.feedRequests());
        assertEquals(1, result.rejectionCounts().get("CONFIGURED_FEED_NOT_AUTHORIZED"));
        verify(fetcher, never()).fetch("https://unapproved.example/feed.xml");
    }

    private static String feedItems(String host, String prefix, int count) {
        StringBuilder xml = new StringBuilder("<rss version='2.0'><channel>");
        for (int i = 0; i < count; i++) xml.append("<item><title>Notícia sem elegibilidade ").append(prefix).append(' ').append(i)
                .append("</title><link>https://").append(host).append("/noticias/item-").append(prefix).append('-').append(i)
                .append("</link><pubDate>Sun, 29 Nov 2026 16:00:00 -0300</pubDate><description>Atualização geral sobre agenda administrativa e informação institucional sem ação social.</description></item>");
        return xml.append("</channel></rss>").toString();
    }
}
