package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SocialNewsPublisherRegistryTest {
    @Test void onlyExplicitlyLicensedPublishersAreEnabledForAutomaticDiscovery() {
        assertEquals(27, SocialNewsPublisherRegistry.all().size());
        assertEquals(java.util.Set.of("agencia-brasil", "agencia-camara"),
                SocialNewsPublisherRegistry.enabled().stream().map(SocialNewsPublisherRegistry.Publisher::id)
                        .collect(java.util.stream.Collectors.toSet()));
        var senate = SocialNewsPublisherRegistry.byId("agencia-senado");
        assertNotNull(senate);
        assertFalse(senate.enabled());
        assertTrue(senate.disabledReason().contains("autor"));
    }

    @Test void exactFeedRegistryAndPublisherLicenseAreIndependentOfGenericHostAllowlist() {
        var policy = new SocialNewsSourcePolicy("example.org");
        assertTrue(policy.permitsFeed("https://www.camara.leg.br/noticias/rss/dinamico/SAUDE"));
        assertTrue(policy.permitsExcerptReuse("www.camara.leg.br"));
        assertTrue(policy.permitsExcerptReuse("agenciabrasil.ebc.com.br"));
        assertFalse(policy.permitsFeed("https://www.camara.leg.br/noticias/rss/dinamico/ECONOMIA"));
        assertFalse(policy.permitsFeed("https://example.org/feed.xml"));
        assertFalse(policy.permitsExcerptReuse("example.org"));
        assertEquals(SocialNewsSourcePolicy.PublicationMode.LICENSED_REPRODUCTION,
                policy.publicationMode("www.camara.leg.br"));
        assertEquals("Agência Câmara", policy.sourceName("www.camara.leg.br"));
    }

    @Test void enabledPublisherRegistryContainsExactlyTheTenConfiguredAuthorizedFeeds() {
        var feeds = SocialNewsPublisherRegistry.enabled().stream().flatMap(publisher -> publisher.feedUrls().stream()).toList();
        assertEquals(10, feeds.size());
        assertEquals(6, SocialNewsPublisherRegistry.byId("agencia-brasil").feedUrls().size());
        assertEquals(4, SocialNewsPublisherRegistry.byId("agencia-camara").feedUrls().size());
        assertEquals(10, feeds.stream().distinct().count());
        assertTrue(feeds.stream().allMatch(url -> url.startsWith("https://")));
    }
}
