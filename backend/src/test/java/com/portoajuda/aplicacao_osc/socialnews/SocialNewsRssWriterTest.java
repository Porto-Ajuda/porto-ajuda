package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.xml.sax.InputSource;

class SocialNewsRssWriterTest {
    @Test void emitsValidEscapedRssWithSourceDateStableGuidAndCategories() throws Exception {
        var writer = new SocialNewsRssWriter("https://portoajuda.example", true,
                new MockEnvironment().withProperty("app.environment", "production"));
        Instant publishedAt = Instant.parse("2026-11-28T14:00:00Z");
        var article = new SocialNewsArticle(1, "https://agenciabrasil.ebc.com.br/acao?id=1", "abc", "Campanha <solidária> & apoio",
                "Resumo seguro & breve.", "Agência Brasil", publishedAt, publishedAt.plusSeconds(604800),
                "Santos", "assistencia-social", 90, "Ação comunitária concreta.", "Trecho local literal.",
                "PUBLISHED", null, publishedAt, null);
        String rss = writer.write(List.of(article), publishedAt.plusSeconds(10));
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var document = factory.newDocumentBuilder().parse(new InputSource(new ByteArrayInputStream(rss.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        var item = (org.w3c.dom.Element) document.getElementsByTagName("item").item(0);
        assertEquals("Campanha <solidária> & apoio", item.getElementsByTagName("title").item(0).getTextContent());
        assertEquals("Resumo seguro & breve.", item.getElementsByTagName("description").item(0).getTextContent());
        assertEquals(article.canonicalUrl(), item.getElementsByTagName("guid").item(0).getTextContent());
        assertEquals(article.canonicalUrl(), item.getElementsByTagName("link").item(0).getTextContent());
        assertEquals("Agência Brasil", item.getElementsByTagName("source").item(0).getTextContent());
        assertEquals(publishedAt, java.time.ZonedDateTime.parse(item.getElementsByTagName("pubDate").item(0).getTextContent(),
                java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant());
        assertEquals(3, item.getElementsByTagName("category").getLength());
    }

    @Test void marksReferenceOnlyArticlesWithoutChangingLegacyItemShape() throws Exception {
        var writer = new SocialNewsRssWriter("https://portoajuda.example", true,
                new MockEnvironment().withProperty("app.environment", "production"));
        Instant publishedAt = Instant.parse("2026-11-29T12:00:00Z");
        var article = new SocialNewsArticle(2, "https://www.peruibe.sp.gov.br/noticia/", "def",
                "PeruÃ­be abre consulta pÃºblica", "Resumo independente.", "Prefeitura de PeruÃ­be",
                publishedAt, publishedAt.plusSeconds(604800), "PeruÃ­be", "educacao", 90,
                "Curadoria manual confirmada.", "Consulta em PeruÃ­be com comunidade.", "PUBLISHED", null,
                publishedAt, null, "REFERENCE_ONLY", "MANUAL_EDITORIAL", "OFFICIAL_INSTITUTIONAL");
        String rss = writer.write(List.of(article), publishedAt.plusSeconds(5));
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var document = factory.newDocumentBuilder().parse(new InputSource(new ByteArrayInputStream(rss.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        var item = (org.w3c.dom.Element) document.getElementsByTagName("item").item(0);
        var categories = item.getElementsByTagName("category");
        assertEquals(4, categories.getLength());
        assertEquals("reference-only", categories.item(0).getTextContent());
    }
}
