package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SocialNewsGeographyEvidenceTest {
    @Test void explicitCityAndUfOverrideIncidentalMentionsOfOtherStates() {
        String sourceText = "Santarém (PA) tem atendimento de saúde para famílias, segundo serviço público em Manaus e no Amazonas.";
        assertEquals("PA", SocialNewsTaxonomy.brazilianStateCode(sourceText));
        assertEquals("Santarém", SocialNewsTaxonomy.brazilianMunicipalityFromText(sourceText));
    }

    @Test void keepsLowercaseConnectorsInsideAConfirmedMunicipalityName() {
        assertEquals("Juiz de Fora", SocialNewsTaxonomy.brazilianMunicipalityBeforeState("Juiz de Fora (MG)"));
    }

    @Test void theWordParaByItselfDoesNotClassifyAnArticleAsPará() {
        assertNull(SocialNewsTaxonomy.brazilianStateCode("Programa oferece apoio para famílias em todo o Brasil."));
        assertEquals("PA", SocialNewsTaxonomy.brazilianStateCode("O serviço chegou ao estado do Pará."));
    }

    @Test void timeZoneMentionsDoNotEstablishAStateLocation() {
        assertNull(SocialNewsTaxonomy.brazilianStateCode("A prova tem início no horário de Brasília."));
        assertEquals("DF", SocialNewsTaxonomy.brazilianStateCode("A prova é realizada em Brasília."));
    }

    @Test void stateAndMunicipalityCanBeExtractedFromPublisherPhrasingWithoutAnUfSuffix() {
        String sourceText = "A cidade de Angra dos Reis, no estado do Rio de Janeiro, recebeu atendimento.";
        assertEquals("RJ", SocialNewsTaxonomy.brazilianStateCode(sourceText));
        assertEquals("Angra dos Reis", SocialNewsTaxonomy.brazilianMunicipalityFromText(sourceText));
    }
}
