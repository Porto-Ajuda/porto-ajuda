package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class SocialNewsArticleValidatorTest {
    private final SocialNewsSourcePolicy policy = new SocialNewsSourcePolicy();
    private final SocialNewsArticleValidator validator = new SocialNewsArticleValidator(policy, 30, 7);
    private final Instant now = Instant.parse("2026-11-28T15:00:00Z");

    @Test void acceptsAllNineMunicipalitiesOnlyWithPublisherPageEvidence() {
        for (String city : cities()) {
            String evidence = evidence(city);
            assertDoesNotThrow(() -> validator.validate(candidate(city, evidence, 90, now.minusSeconds(60)), page(evidence, now.minusSeconds(60)), now));
        }
    }
    @Test void rejectsMunicipalitiesOutsideBaixadaSantista() {
        String evidence = evidence("Registro");
        assertCode("GEOGRAPHY_NOT_CONFIRMED", () -> validator.validate(candidate("Registro", evidence, 90, now), page(evidence, now), now));
    }

    @Test void acceptsStateAndNationwideArticlesOnlyWithPublisherGeographicEvidence() {
        String stateEvidence = "A iniciativa de educação em Matias Barbosa (MG) oferece atendimento gratuito a famílias da comunidade local.";
        var stateCandidate = new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/state", "Agência Brasil",
                "Iniciativa de educação em Matias Barbosa", now, stateEvidence, summary(), "Matias Barbosa", "educacao", 95,
                "Conteúdo social estadual com evidência textual da fonte.", stateEvidence, "STATE", "MG", 50);
        var state = validator.validate(stateCandidate, page(stateEvidence, now), now);
        assertEquals("STATE", state.geographicScope());
        assertEquals("MG", state.stateCode());
        assertEquals("Matias Barbosa", state.municipality());

        String nationalEvidence = "Programa nacional de educação beneficia estudantes e famílias em todo o Brasil com atendimento gratuito.";
        var nationalCandidate = new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/national", "Agência Brasil",
                "Programa nacional de educação", now, nationalEvidence, summary(), null, "educacao", 90,
                "Iniciativa nacional com abrangência confirmada pela publicação.", nationalEvidence, "NATIONAL", null, 50);
        var national = validator.validate(nationalCandidate, page(nationalEvidence, now), now);
        assertEquals("NATIONAL", national.geographicScope());
        assertNull(national.municipality());
        assertNull(national.stateCode());
    }
    @Test void originalPublicationCanVerifyLocationAndImpactMissingFromTheFeedExcerpt() {
        String feedExcerpt = "A prefeitura decretou emergência e enviou equipes para atendimento.";
        String sourceText = "A Prefeitura de Santarém (PA) decretou situação de emergência em saúde pública por causa das queimadas. A medida protege moradores e envia equipes para atendimento às famílias afetadas.";
        var candidate = new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/meio-ambiente/noticia/santarem", "Agência Brasil",
                "Santarém decreta emergência", now, feedExcerpt, null, null, "emergencias", 30,
                "A fonte original confirma local, ação e grupo atendido.", feedExcerpt, "UNVERIFIED", null, 20);
        var page = new ArticlePageMetadata("Santarém decreta emergência", "", List.of(now.toString()), sourceText);
        var validated = validator.validate(candidate, page, now);
        assertEquals("STATE", validated.geographicScope());
        assertEquals("PA", validated.stateCode());
        assertEquals("Santarém", validated.municipality());
        assertTrue(validated.socialRelevanceScore() >= 30);
    }
    @Test void usesPublisherPublicationDateAndEnforcesExactSevenDayWindow() {
        String evidence = evidence("Santos");
        Instant cutoff = now.minusSeconds(7 * 86400L);
        assertDoesNotThrow(() -> validator.validate(candidate("Santos", evidence, 90, cutoff), page(evidence, cutoff), now));
        assertCode("ARTICLE_EXPIRED", () -> validator.validate(candidate("Santos", evidence, 90, cutoff.minusSeconds(1)), page(evidence, cutoff.minusSeconds(1)), now));
        assertCode("FUTURE_PUBLICATION_DATE", () -> validator.validate(candidate("Santos", evidence, 90, now.plusSeconds(1)), page(evidence, now.plusSeconds(1)), now));
        assertCode("PUBLICATION_DATE_UNVERIFIED", () -> validator.validate(candidate("Santos", evidence, 90, now), new ArticlePageMetadata("Título da matéria", "", List.of(), evidence), now));
    }
    @Test void rejectsModelDateConflictsAndDisagreedPublisherDateFields() {
        String evidence = evidence("Santos");
        var candidate = candidate("Santos", evidence, 90, now.minusSeconds(600));
        assertCode("PUBLICATION_DATE_CONFLICT", () -> validator.validate(candidate, page(evidence, now.minusSeconds(1200)), now));
        var disagreement = new ArticlePageMetadata("Título da matéria", "", List.of(now.toString(), now.minusSeconds(300).toString()), evidence);
        assertCode("PUBLICATION_DATE_UNVERIFIED", () -> validator.validate(candidate, disagreement, now));
    }
    @Test void usesThePublisherVisibleLocalPublicationDateWhenMachineDateMetadataConflicts() {
        String evidence = evidence("Santos");
        Instant rssAndVisibleDate = Instant.parse("2026-11-27T17:21:00Z");
        var candidate = candidate("Santos", evidence, 90, rssAndVisibleDate);
        var page = new ArticlePageMetadata("Título da matéria", "", List.of("2026-11-27T20:21:00Z"), evidence,
                List.of(rssAndVisibleDate.toString()));
        var validated = validator.validate(candidate, page, now);
        assertEquals(rssAndVisibleDate, validated.publishedAt());
    }
    @Test void rejectsGenericBrazilMentionAsUnconfirmedNationwideScope() {
        String evidence = "Programa de educação beneficia estudantes brasileiros após uma visita ao Brasil e oferece incentivo à permanência escolar.";
        var candidate = new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/brazil", "Agência Brasil",
                "Programa de educação", now, evidence, summary(), null, "educacao", 0,
                "A abrangência nacional precisa estar expressa pela fonte original.", evidence, "UNVERIFIED", null, 50);
        var page = new ArticlePageMetadata("Programa de educação", "", List.of(now.toString()), evidence);
        assertCode("GEOGRAPHY_NOT_CONFIRMED", () -> validator.validate(candidate, page, now));
    }
    @Test void totalRankingScoreIsNotAnEligibilityThresholdAndSocialRelevanceStillIs() {
        String evidence = evidence("Santos");
        Instant sixDaysAgo = now.minusSeconds(6 * 86_400L);
        var olderEligible = validator.validate(candidate("Santos", evidence, 44, sixDaysAgo), page(evidence, sixDaysAgo), now);
        assertTrue(olderEligible.relevanceScore() < 75);
        String lowSocial = "Dados de saúde registram casos de covid entre adultos no Brasil.";
        var lowCandidate = new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/low-social", "Agência Brasil",
                "Dados de saúde", now, lowSocial, null, null, "saude", 50,
                "Fonte menciona dados de saúde, sem evidência de benefício ou iniciativa.", lowSocial, "NATIONAL", null, 20);
        assertCode("SOCIAL_RELEVANCE_NOT_CONFIRMED", () -> validator.validate(lowCandidate,
                new ArticlePageMetadata("Dados de saúde", "", List.of(now.toString()), lowSocial), now));
        var invalidCause = candidate("Santos", evidence, 90, now, "fake-cause", summary());
        assertCode("INVALID_CAUSE", () -> validator.validate(invalidCause, page(evidence, now), now));
        assertCode("SUMMARY_LENGTH_INVALID", () -> validator.validate(candidate("Santos", evidence, 90, now, "assistencia-social", "Curto."), page(evidence, now), now));
        var sourcePageWins = validator.validate(candidate("Santos", evidence("Guarujá"), 90, now), page(evidence, now), now);
        assertEquals("Santos", sourcePageWins.municipality());
    }
    @Test void rejectsHighEnoughCauseAndBeneficiaryPointsWithoutAConcreteInitiative() {
        String text = "A Prefeitura de Santos divulgou dados de saúde sobre pacientes e famílias atendidas na cidade.";
        var candidate = new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/statistics", "Agência Brasil",
                "Dados de saúde em Santos", now, text, null, "Santos", "saude", 60,
                "A fonte relata dados sobre saúde e famílias, sem ação concreta descrita.", text,
                "REGIONAL", "SP", 30);
        var page = new ArticlePageMetadata("Dados de saúde em Santos", "", List.of(now.toString()), text);
        assertCode("SOCIAL_INITIATIVE_NOT_CONFIRMED", () -> validator.validate(candidate, page, now));
    }
    @Test void rejectsFabricatedSourceAttributionAndLongCopiedPassages() {
        String evidence = evidence("Santos");
        var wrongSource = new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/1", "Fonte inventada", "Ação comunitária", now,
                evidence, summary(), "Santos", "assistencia-social", 90, "A iniciativa local beneficia moradores da cidade.", evidence);
        assertCode("SOURCE_ATTRIBUTION_INVALID", () -> validator.validate(wrongSource, page(evidence, now), now));
        String copied = evidence + " para apoiar moradores da cidade com atendimento gratuito e participação comunitária.";
        var copy = candidate("Santos", copied, 90, now, "assistencia-social", copied);
        assertDoesNotThrow(() -> validator.validate(copy, page(copied, now), now));
    }
    @Test void carriesOnlyAnAuthorizedArticleFigureAndItsPhotographicAttributionIntoValidatedData() {
        String evidence = evidence("Santos");
        var candidate = candidate("Santos", evidence, 90, now);
        String imageUrl = "https://imagens.ebc.com.br/hash/1170x700/smart/https://agenciabrasil.ebc.com.br/sites/default/files/photo.jpg.jpeg?itok=abc";
        var image = new SocialNewsImageCandidate(imageUrl, "Tomaz Silva/Agência Brasil",
                "© Tomaz Silva/Agência Brasil", "Ação comunitária", "article-figure");
        var page = new ArticlePageMetadata("Prefeitura publica campanha de apoio comunitário", "",
                List.of(now.toString()), evidence, List.of(), List.of(image));
        var licensed = new SocialNewsArticleValidator(policy, 30, 7, true).validate(candidate, page, now);
        assertEquals(imageUrl, licensed.imageUrl());
        assertEquals("Tomaz Silva/Agência Brasil", licensed.imageAuthor());
        assertEquals("© Tomaz Silva/Agência Brasil", licensed.imageCredit());
        assertEquals("Ação comunitária", licensed.imageCaption());
        assertTrue(licensed.imageAuthorizationEvidence().contains("agenciabrasil.ebc.com.br/sobre"));

        var uncredited = new ArticlePageMetadata("Prefeitura publica campanha de apoio comunitário", "",
                List.of(now.toString()), evidence, List.of(), List.of(
                        new SocialNewsImageCandidate(imageUrl, null, null, "Sem crédito", "article-figure")));
        var rejectedByPolicy = new SocialNewsArticleValidator(policy, 30, 7, true).validate(candidate, uncredited, now);
        assertNull(rejectedByPolicy.imageUrl());
    }
    @Test void parsesPublisherRfc822AndIsoPublicationDates() {
        assertEquals(Instant.parse("2026-11-28T13:00:00Z"), SocialNewsArticleValidator.parseDate("Sat, 28 Nov 2026 10:00:00 -0300"));
        assertEquals(now, SocialNewsArticleValidator.parseDate(now.toString()));
        assertNull(SocialNewsArticleValidator.parseDate("not-a-publication-date"));
    }
    private SocialNewsCandidate candidate(String city, String evidence, int score, Instant date) { return candidate(city, evidence, score, date, "assistencia-social", summary()); }
    private SocialNewsCandidate candidate(String city, String evidence, int score, Instant date, String cause, String text) {
        return new SocialNewsCandidate("https://agenciabrasil.ebc.com.br/noticias/" + SocialNewsTaxonomy.normalize(city).replace(' ', '-') + (date == null ? "missing" : date.getEpochSecond()),
                "Ag\u00eancia Brasil", "Prefeitura de " + city + " promove campanha de apoio comunitário", date, evidence, text, city, cause, score,
                "A ação tem benefício comunitário direto e local.", evidence);
    }
    private ArticlePageMetadata page(String evidence, Instant date) { return new ArticlePageMetadata("Prefeitura publica campanha de apoio comunitário", "", List.of(date.toString()), evidence); }
    private static String evidence(String city) { return "Prefeitura de " + city + " promove campanha de assistência social e arrecadação de alimentos para famílias da comunidade local."; }
    private static String summary() { return "A iniciativa municipal organiza pontos de arrecadação e mobiliza equipes comunitárias para distribuir apoio a famílias da cidade. A ação informa como participar e prioriza pessoas em situação de vulnerabilidade, com atendimento público gratuito."; }
    private static List<String> cities() { return List.of("Santos", "São Vicente", "Praia Grande", "Guarujá", "Cubatão", "Bertioga", "Mongaguá", "Itanhaém", "Peruíbe"); }
    private static void assertCode(String code, org.junit.jupiter.api.function.Executable action) { assertEquals(code, assertThrows(SocialNewsArticleValidator.CandidateRejected.class, action).code()); }
}
