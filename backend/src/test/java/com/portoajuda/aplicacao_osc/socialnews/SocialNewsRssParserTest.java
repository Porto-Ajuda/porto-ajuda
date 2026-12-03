package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SocialNewsRssParserTest {
    private final SocialNewsRssParser parser = new SocialNewsRssParser(new SocialNewsSourcePolicy());
    private final Instant now = Instant.parse("2026-11-28T15:00:00Z");

    @Test void readsPublisherRssPubDateAndOriginalItemLink() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?><rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/"><channel>
                <title>Fonte</title><lastBuildDate>Sat, 28 Nov 2026 14:00:00 -0300</lastBuildDate>
                <item><title>Campanha comunitária em Santos</title><dc:creator>EBC</dc:creator><link>https://agenciabrasil.ebc.com.br/noticias/campanha</link>
                <pubDate>Sat, 28 Nov 2026 10:00:00 -0300</pubDate>
                <description><![CDATA[<p>Prefeitura de Santos promove campanha para atender famílias da comunidade local.</p>]]></description></item>
                </channel></rss>
                """;
        var result = parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", xml), now, 10);
        assertEquals(1, result.items().size());
        var item = result.items().getFirst();
        assertEquals("https://agenciabrasil.ebc.com.br/noticias/campanha", item.sourceUrl());
        assertEquals("Agência Brasil", item.sourceName());
        assertEquals(Instant.parse("2026-11-28T13:00:00Z"), item.publishedAt());
        assertTrue(item.excerpt().contains("famílias"));
        assertEquals("EBC", item.publisherAuthor());
        assertFalse(item.excerpt().contains("<p>"));
    }

    @Test void usesAtomPublishedAndNeverTheModifiedUpdatedField() {
        String xml = """
                <feed xmlns="http://www.w3.org/2005/Atom"><title>Fonte</title>
                <entry><title>Ação social em Santos</title><link rel="alternate" href="https://agenciabrasil.ebc.com.br/noticias/acao"/>
                <published>2026-11-27T10:00:00-03:00</published><updated>2026-11-28T14:00:00-03:00</updated>
                <summary>Prefeitura de Santos oferece atendimento gratuito a famílias da comunidade.</summary></entry></feed>
                """;
        var result = parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", xml), now, 10);
        assertEquals(Instant.parse("2026-11-27T13:00:00Z"), result.items().getFirst().publishedAt());
    }

    @Test void rejectsMissingUnparseableFutureExpiredAndForeignPublisherLinks() {
        String missingDate = item("https://agenciabrasil.ebc.com.br/noticias/1", "");
        assertEquals(1, parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", rss(missingDate)), now, 10).missingDates());
        String future = item("https://agenciabrasil.ebc.com.br/noticias/2", "Sun, 29 Nov 2026 10:00:00 -0300");
        assertEquals(1, parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", rss(future)), now, 10).futureDates());
        String old = item("https://agenciabrasil.ebc.com.br/noticias/3", "Fri, 20 Nov 2026 10:00:00 -0300");
        assertEquals(1, parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", rss(old)), now, 10).expiredDates());
        String foreign = item("https://example.org/noticias/4", "Sat, 28 Nov 2026 10:00:00 -0300");
        assertEquals(1, parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", rss(foreign)), now, 10).invalidItems());
    }

    @Test void blocksDtdAndExternalEntityPayloads() {
        String xxe = """
                <?xml version="1.0"?><!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/"><channel><item><title>&xxe;</title></item></channel></rss>
                """;
        assertThrows(SocialNewsRssParser.FeedParseFailure.class,
                () -> parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", xxe), now, 10));
    }

    @Test void boundsNumberOfItemsAndDescriptionExcerpt() {
        String longDescription = "Prefeitura de Santos promove campanha para atender famílias da comunidade local. ".repeat(30);
        String xml = "<rss version='2.0'><channel>" + itemWithDescription(
                "https://agenciabrasil.ebc.com.br/noticias/5", "Sat, 28 Nov 2026 10:00:00 -0300", longDescription)
                + "</channel></rss>";
        var parsed = parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", xml), now, 1);
        assertEquals(1, parsed.items().size());
        assertTrue(parsed.items().getFirst().excerpt().length() <= 600);
    }

    @Test void extractsMediaContentAndThumbnailAsCandidatesWithoutAssumingReusePermission() {
        String xml = """
                <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/"><channel><item>
                <title>Projeto social em Santos</title><link>https://agenciabrasil.ebc.com.br/noticias/projeto</link>
                <pubDate>Sat, 28 Nov 2026 10:00:00 -0300</pubDate>
                <description>Prefeitura de Santos oferece atendimento gratuito a famílias da comunidade local.</description>
                <media:credit>Ana Silva/Agência Brasil</media:credit>
                <media:content url="https://agenciabrasil.ebc.com.br/foto.jpg" medium="image"/>
                <media:thumbnail url="https://agenciabrasil.ebc.com.br/thumb.jpg"/>
                </item></channel></rss>
                """;
        var item = parser.parse(feed("https://agenciabrasil.ebc.com.br/rss.xml", xml), now, 10).items().getFirst();
        assertEquals(2, item.imageCandidates().size());
        assertEquals("Ana Silva/Agência Brasil", item.imageCandidates().getFirst().author());
        assertEquals("https://agenciabrasil.ebc.com.br/foto.jpg", item.imageCandidates().getFirst().url());
    }

    private static SafeSocialNewsFeedFetcher.FetchedFeed feed(String url, String xml) {
        return new SafeSocialNewsFeedFetcher.FetchedFeed(url, "application/rss+xml",
                xml.getBytes(StandardCharsets.UTF_8));
    }
    private static String rss(String entry) { return "<rss version='2.0'><channel>" + entry + "</channel></rss>"; }
    private static String item(String url, String date) { return itemWithDescription(url, date,
            "Prefeitura de Santos oferece atendimento gratuito a famílias da comunidade local."); }
    private static String itemWithDescription(String url, String date, String description) {
        return "<item><title>Ação social em Santos</title><link>" + url + "</link>"
                + (date.isBlank() ? "" : "<pubDate>" + date + "</pubDate>")
                + "<description><![CDATA[" + description + "]]></description></item>";
    }
}
