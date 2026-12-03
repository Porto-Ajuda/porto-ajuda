package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeterministicSocialNewsClassifierTest {
    private final Instant now = Instant.parse("2026-11-29T12:00:00Z");
    private final DeterministicSocialNewsClassifier classifier = new DeterministicSocialNewsClassifier(new SocialNewsSourcePolicy());

    @Test void classifiesLocalLicensedPublisherExcerptWithoutAnExternalModel() {
        String excerpt = "A Prefeitura de Santos promove campanha de arrecadação de alimentos para famílias da comunidade. Moradores podem participar e entregar alimentos nos pontos de coleta.";
        var result = classifier.classify(List.of(item("Santos recebe campanha solidária", excerpt, now.minusSeconds(3600), "EBC")), now, 10);
        assertEquals(1, result.candidates().size());
        var candidate = result.candidates().getFirst();
        assertEquals("Santos", candidate.municipality());
        assertEquals("alimentacao", candidate.causeId());
        assertEquals(SocialNewsRanking.total(candidate.socialRelevanceScore(), now.minusSeconds(3600), now, 7,
                SocialNewsGeographicScope.REGIONAL), candidate.relevanceScore());
        assertEquals(excerpt, candidate.summary());
        assertTrue(result.rejectionCounts().isEmpty());
    }

    @Test void keepsVerifiedSocialNewsOlderThan24HoursAtTheBaseRelevanceScore() {
        String excerpt = "A iniciativa oferece atendimento gratuito a famílias de Praia Grande e beneficia moradores em situação de vulnerabilidade social.";
        var result = classifier.classify(List.of(item("Atendimento social em Praia Grande", excerpt, now.minusSeconds(2 * 86_400L), "EBC")), now, 10);
        assertEquals(1, result.candidates().size());
        var candidate = result.candidates().getFirst();
        assertEquals(45, candidate.socialRelevanceScore());
        assertEquals(SocialNewsRanking.total(candidate.socialRelevanceScore(), now.minusSeconds(2 * 86_400L), now, 7,
                SocialNewsGeographicScope.REGIONAL), candidate.relevanceScore());
        assertEquals("REGIONAL", result.candidates().getFirst().geographicScope());
    }

    @Test void ranksRegionalStateAndNationalSocialInitiativesAndLeavesNationalMunicipalityEmpty() {
        String regional = "Campanha de arrecadação de alimentos em Santos oferece atendimento gratuito a famílias da comunidade local.";
        String state = "Campanha de arrecadação de alimentos em Matias Barbosa (MG) oferece atendimento gratuito a famílias da comunidade local.";
        String national = "Programa nacional de educação beneficia estudantes e famílias em todo o Brasil com apoio gratuito.";
        assertEquals("MG", SocialNewsTaxonomy.brazilianStateCode(state));
        assertEquals("Matias Barbosa", SocialNewsTaxonomy.brazilianMunicipalityBeforeState(state));
        var result = classifier.classify(List.of(
                item("Campanha social em Santos", regional, now.minusSeconds(3600), "EBC"),
                item("Campanha social em Matias Barbosa", state, now.minusSeconds(3600), "EBC"),
                item("Programa nacional de educação", national, now.minusSeconds(3600), "EBC")), now, 10);
        assertEquals(3, result.candidates().size());
        assertEquals("REGIONAL", result.candidates().get(0).geographicScope());
        var regionalCandidate = result.candidates().get(0);
        assertEquals(SocialNewsRanking.total(regionalCandidate.socialRelevanceScore(), now.minusSeconds(3600), now, 7,
                SocialNewsGeographicScope.REGIONAL), regionalCandidate.relevanceScore());
        var stateCandidate = result.candidates().stream().filter(c -> "STATE".equals(c.geographicScope())).findFirst().orElseThrow();
        assertEquals("MG", stateCandidate.stateCode());
        assertEquals("Matias Barbosa", stateCandidate.municipality());
        var nationalCandidate = result.candidates().stream().filter(c -> "NATIONAL".equals(c.geographicScope())).findFirst().orElseThrow();
        assertNull(nationalCandidate.municipality());
        assertNull(nationalCandidate.stateCode());
        assertEquals(SocialNewsRanking.total(nationalCandidate.socialRelevanceScore(), now.minusSeconds(3600), now, 7,
                SocialNewsGeographicScope.NATIONAL), nationalCandidate.relevanceScore());
    }

    @Test void rejectsForeignAndNonSocialContentAndGeographicPriorityCannotReplaceSocialMinimum() {
        var foreign = item("Campanha de alimentos na Argentina", "Campanha de arrecadação de alimentos beneficia famílias e oferece atendimento gratuito na Argentina.", now, "EBC");
        var unrelated = item("Economia e mercado", "A bolsa registra alta nesta terça, com investidores avaliando os preços.", now, "EBC");
        var result = classifier.classify(List.of(foreign, unrelated), now, 10);
        assertTrue(result.candidates().isEmpty());
        assertEquals(1, result.rejectionCounts().get("FOREIGN_ARTICLE"));
        assertFalse(result.rejectionCounts().containsKey("GEOGRAPHY_NOT_CONFIRMED"));
    }

    @Test void aGenericBrazilMentionDoesNotInventNationalScope() {
        String excerpt = "Programa de educação beneficia estudantes brasileiros após uma visita ao Brasil e oferece incentivo à permanência escolar.";
        var result = classifier.classify(List.of(item("Programa de educação", excerpt, now, "EBC")), now, 10);
        assertEquals(1, result.candidates().size());
        assertEquals("UNVERIFIED", result.candidates().getFirst().geographicScope());
        assertNull(result.candidates().getFirst().stateCode());
    }

    @Test void rejectsUnconfirmedGeographyCommercialContentMissingDatesAndPartnerMaterial() {
        var items = List.of(
                item("Campanha de alimentos", "Campanha de arrecadação de alimentos beneficia famílias com atendimento gratuito.", now, "EBC"),
                item("Promoção em Santos", "Compre agora em Santos com cupom e desconto em alimento.", now, "EBC"),
                item("Campanha social em Santos", "Campanha de arrecadação de alimentos beneficia famílias da cidade.", null, "EBC"),
                item("Ação social em Santos", "Campanha de arrecadação de alimentos beneficia famílias da cidade.", now, "Reuters"));
        var result = classifier.classify(items, now, 10);
        assertEquals(1, result.candidates().size());
        assertEquals("UNVERIFIED", result.candidates().getFirst().geographicScope());
        assertEquals(1, result.rejectionCounts().get("COMMERCIAL_CONTENT"));
        assertEquals(1, result.rejectionCounts().get("PARTNER_CONTENT_NOT_REUSED"));
        assertEquals(1, result.rejectionCounts().get("PUBLICATION_DATE_UNVERIFIED"));
    }

    private SocialNewsFeedItem item(String title, String excerpt, Instant publishedAt, String author) {
        return new SocialNewsFeedItem("https://agenciabrasil.ebc.com.br/noticia/2026/11/item", "Agência Brasil",
                title, excerpt, publishedAt, author);
    }
}
