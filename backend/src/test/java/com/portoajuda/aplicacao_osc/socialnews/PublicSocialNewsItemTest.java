package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PublicSocialNewsItemTest {
    @Test void presentsLegacyMunicipalRowsAsRegionalWithoutDatabaseBackfill() {
        Instant date = Instant.parse("2026-11-29T12:00:00Z");
        var legacy = new SocialNewsArticle(1, "https://agenciabrasil.ebc.com.br/legacy", "hash", "Título", null,
                "Agência Brasil", date, date.plusSeconds(604800), "Santos", "educacao", 75,
                "Justificativa", "Evidência", "PUBLISHED", null, date, null);
        var item = PublicSocialNewsItem.from(legacy);
        assertEquals("REGIONAL", item.geographicScope());
        assertEquals("SP", item.stateCode());
    }

    @Test void serializesAuthorizedPhotographicCreditAndCaptionThroughThePublicJsonDto() throws Exception {
        Instant date = Instant.parse("2026-11-30T12:00:00Z");
        var article = new SocialNewsArticle(2, "https://agenciabrasil.ebc.com.br/news", "b".repeat(64),
                "Ação social", "Resumo factual", "Agência Brasil", date, date.plusSeconds(604800), "Santos",
                "educacao", 90, "Classificação verificada pela publicação.", "Iniciativa em Santos para estudantes.",
                "PUBLISHED", null, date, "https://imagens.ebc.com.br/photo.webp", "LICENSED_REPRODUCTION",
                "RSS_ATOM", "LICENSED_JOURNALISTIC", "REGIONAL", "SP", 45,
                "Rafa Neddermeyer/Agência Brasil", "© Rafa Neddermeyer/Agência Brasil", "Estudantes em atividade",
                "Uso não comercial com crédito de autoria; https://agenciabrasil.ebc.com.br/sobre");
        String json = tools.jackson.databind.json.JsonMapper.builder().build()
                .writeValueAsString(PublicSocialNewsItem.from(article));
        assertTrue(json.contains("\"imageAuthor\":\"Rafa Neddermeyer/Agência Brasil\""));
        assertTrue(json.contains("\"imageCredit\":\"© Rafa Neddermeyer/Agência Brasil\""));
        assertTrue(json.contains("\"imageCaption\":\"Estudantes em atividade\""));
    }
}
