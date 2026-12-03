package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SocialNewsRelevanceScorerTest {
    @Test void recognizesPublicBenefitsCommunityProjectsAndEducationalInitiatives() {
        String publicBenefit = "O programa Pé-de-Meia oferece incentivo financeiro a estudantes do ensino médio público e da EJA.";
        String communityProject = "Projeto comunitário distribui cestas básicas e atende famílias de baixa renda.";
        String educationalInitiative = "Matrículas abertas para curso gratuito de educação de jovens e adultos.";
        assertEquals("educacao", SocialNewsRelevanceScorer.causeId(publicBenefit));
        assertTrue(SocialNewsRelevanceScorer.score("educacao", publicBenefit) >= 30);
        assertEquals("alimentacao", SocialNewsRelevanceScorer.causeId(communityProject));
        assertTrue(SocialNewsRelevanceScorer.score("alimentacao", communityProject) >= 30);
        assertEquals("educacao", SocialNewsRelevanceScorer.causeId(educationalInitiative));
        assertTrue(SocialNewsRelevanceScorer.score("educacao", educationalInitiative) >= 30);
    }

    @Test void rejectsARelevantTopicWithoutAnInitiativeOrBeneficiaryConnectionAtTheMinimum() {
        String statisticsOnly = "Dados de saúde registram novos casos da doença no Brasil.";
        assertEquals(20, SocialNewsRelevanceScorer.score("saude", statisticsOnly));
        assertTrue(SocialNewsRelevanceScorer.score("saude", statisticsOnly) < 30);
        assertEquals(20, SocialNewsRelevanceScorer.score("saude", "Dados de saude sem programa, atendimento ou beneficio social."));
    }

    @Test void distinguishesIssueStatisticsFromConcreteSocialProgramsAndPublicActions() {
        assertFalse(SocialNewsRelevanceScorer.hasConfirmedInitiative(
                "Brasil tem milhares de crianças em união conjugal, segundo levantamento estatístico."));
        assertTrue(SocialNewsRelevanceScorer.hasConfirmedInitiative(
                "Estados fazem Dia D contra dengue com vacinação e ações de prevenção."));
        assertTrue(SocialNewsRelevanceScorer.hasConfirmedInitiative(
                "O selo Não é Não é lançado para orientar bares na prevenção da violência contra mulheres."));
        assertTrue(SocialNewsRelevanceScorer.hasConfirmedInitiative(
                "O STF decidiu que estados e municípios devem pagar o piso salarial nacional do magistério público."));
    }

    @Test void choosesTheCauseStatedInTheOriginalHeadlineOverAnIncidentalFeedCause() {
        assertEquals("mulheres", SocialNewsRelevanceScorer.verifiedCauseId(
                "Selo Não é Não: Mulheres Seguras é lançado em bares brasileiros", "", "", "criancas-adolescentes"));
        assertEquals("assistencia-social", SocialNewsRelevanceScorer.verifiedCauseId(
                "Lideranças comunitárias discutem saberes tradicionais", "", "Festival Pautas Sociais sobre desenvolvimento comunitário", "educacao"));
    }
}
