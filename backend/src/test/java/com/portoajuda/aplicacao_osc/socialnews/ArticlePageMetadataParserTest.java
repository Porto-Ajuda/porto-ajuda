package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ArticlePageMetadataParserTest {
    @Test void readsThePublisherVisiblePublicationTimeInSaoPauloWhenMachineMetadataHasAnOffsetBug() {
        var parser = new ArticlePageMetadataParser(JsonMapper.builder().build());
        var page = parser.parse("""
                <html><head><title>Notícia</title>
                <meta property="article:published_time" content="2026-11-27T17:21:00-03:00"></head>
                <body><article><div>Publicado em 27/11/2026 - 14:21</div>
                <p>Iniciativa nacional oferece atendimento social.</p></article></body></html>
                """);
        assertEquals("2026-11-27T17:21:00-03:00", page.publicationDates().getFirst());
        assertEquals(Instant.parse("2026-11-27T17:21:00Z").toString(), page.displayedPublicationDates().getFirst());
    }

    @Test void prefersThePrimaryArticleBodyOverNavigationAndRelatedArticleGeography() {
        var parser = new ArticlePageMetadataParser(JsonMapper.builder().build());
        var page = parser.parse("""
                <html><body><nav>Prefeitura de Santos notícias de São Paulo</nav>
                <article><h1>Programa nacional de educação</h1>
                <p>Programa nacional de educação oferece apoio a estudantes de todo o Brasil.</p></article>
                <aside>Campanha em Santos</aside></body></html>
                """);
        assertTrue(page.visibleText().contains("Programa nacional"));
        assertFalse(page.visibleText().contains("Prefeitura de Santos"), page.visibleText());
        assertFalse(page.visibleText().contains("Campanha em Santos"), page.visibleText());
    }

    @Test void extractsOpenGraphJsonLdAndArticleFigureImagesWithoutTreatingMetadataAsPermission() {
        var parser = new ArticlePageMetadataParser(JsonMapper.builder().build());
        var page = parser.parse("""
                <html><head><meta property="og:image" content="https://agenciabrasil.ebc.com.br/image/lead.jpg">
                <script type="application/ld+json">{"@type":"NewsArticle","author":{"name":"Foto: Ana Silva/Agência Brasil"},"image":{"url":"https://agenciabrasil.ebc.com.br/image/json.jpg","creditText":"Ana Silva/Agência Brasil"}}</script></head>
                <body><article><figure><img src="/image/figure.jpg" alt="Atendimento social">
                <figcaption>Foto: Ana Silva/Agência Brasil — Ação comunitária</figcaption></figure>
                <p>Conteúdo principal da publicação com informação suficiente para validar o contexto.</p></article>
                <figure class="related"><img src="https://agenciabrasil.ebc.com.br/image/recommend.jpg"></figure></body></html>
                """, "https://agenciabrasil.ebc.com.br/noticia/123");
        assertTrue(page.imageCandidates().stream().anyMatch(image -> image.url().endsWith("lead.jpg")));
        assertTrue(page.imageCandidates().stream().anyMatch(image -> image.url().endsWith("json.jpg")
                && image.credit().contains("Agência Brasil")), page.imageCandidates().toString());
        assertTrue(page.imageCandidates().stream().anyMatch(image -> image.url().endsWith("figure.jpg")
                && image.caption().contains("Atendimento social")
                && image.author() != null
                && image.credit() != null
                && image.extractionSource().equals("article-figure")));
        assertFalse(page.imageCandidates().stream().anyMatch(image -> image.url().endsWith("recommend.jpg")));
        assertTrue(page.imageCandidates().stream().filter(image -> image.url().endsWith("lead.jpg"))
                .allMatch(image -> image.author() == null && image.credit() == null));
    }

    @Test void extractsTheActualAgenciaBrasilDrupalFigureCreditAndSeparatesAltTitleAndPhotographer() {
        var parser = new ArticlePageMetadataParser(JsonMapper.builder().build());
        var page = parser.parse("""
                <html><body><div class="node node-conteudo clearfix">
                  <div class="capa-materia rel-position"><figure>
                    <img src="https://imagens.ebc.com.br/hash/1170x700/smart/https://agenciabrasil.ebc.com.br/sites/default/files/thumbnails/image/photo.jpg.jpeg?itok=abc"
                         alt="São Paulo, ação comunitária no centro da cidade. Foto: Paulo Pinto/Agência Brasil"
                         title="Paulo Pinto/Agência Brasil" id="media-123">
                    <figcaption class="credito-foto abs-position fullwidth">&#169; PAULO PINTO/AGÊNCIA BRASIL</figcaption>
                  </figure></div><p>Texto principal da matéria com informação editorial suficiente.</p>
                </div><aside><figure class="related"><img src="https://agenciabrasil.ebc.com.br/recommend.jpg"></figure></aside></body></html>
                """, "https://agenciabrasil.ebc.com.br/direitos-humanos/noticia/teste");
        var image = page.imageCandidates().stream().filter(candidate -> candidate.extractionSource().equals("article-figure"))
                .findFirst().orElseThrow();
        assertTrue(image.url().startsWith("https://imagens.ebc.com.br/"));
        assertEquals("Paulo Pinto/Agência Brasil", image.author());
        assertTrue(image.credit().contains("PAULO PINTO/AGÊNCIA BRASIL"));
        assertTrue(image.caption().contains("ação comunitária"));
        assertFalse(page.imageCandidates().stream().anyMatch(candidate -> candidate.url().endsWith("recommend.jpg")));
    }
}
