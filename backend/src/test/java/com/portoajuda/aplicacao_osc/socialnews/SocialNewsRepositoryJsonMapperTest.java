package com.portoajuda.aplicacao_osc.socialnews;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import tools.jackson.databind.json.JsonMapper;

class SocialNewsRepositoryJsonMapperTest {

    @Test
    @SuppressWarnings("unchecked")
    void fillsOnlyImageAttributionColumnsForAnUnenrichedPublishedArticle() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SocialNewsRepository repository = new SocialNewsRepository(jdbc, JsonMapper.builder().build());
        org.springframework.test.util.ReflectionTestUtils.setField(repository, "imageAttributionColumnsPresent", true);
        when(jdbc.update(anyString(), org.mockito.ArgumentMatchers.<Object[]>any())).thenReturn(1);

        repository.updatePublishedImageMetadata(24, "https://imagens.ebc.com.br/photo.webp",
                "Rafa Neddermeyer/Agência Brasil", "© Rafa Neddermeyer/Agência Brasil", "Foto de estudantes",
                "Uso não comercial; crédito de autoria da Agência Brasil; https://agenciabrasil.ebc.com.br/sobre");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> values = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(sql.capture(), values.capture());
        assertEquals(true, sql.getValue().contains("SET image_url = ?, image_author = ?, image_credit = ?, image_caption = ?"));
        assertEquals(true, sql.getValue().contains("image_authorization_evidence = ?"));
        assertEquals(false, sql.getValue().contains("updated_at"));
        assertEquals(true, sql.getValue().contains("WHERE id = ? AND status = 'PUBLISHED'"));
        assertEquals(true, sql.getValue().contains("AND image_url IS NULL"));
        assertEquals(true, sql.getValue().contains("image_author IS NULL AND image_credit IS NULL"));
        assertEquals(true, sql.getValue().contains("image_caption IS NULL AND image_authorization_evidence IS NULL"));
        assertEquals(24L, values.getValue()[5]);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchesEditorialArticlesOnTheDatabasePageAndCountsPublishedArticles() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SocialNewsRepository repository = new SocialNewsRepository(jdbc, JsonMapper.builder().build());
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<SocialNewsArticle>>any(),
                org.mockito.ArgumentMatchers.<Object[]>any())).thenReturn(List.of());

        repository.adminArticles("PUBLISHED", "santos", 20, 0);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), org.mockito.ArgumentMatchers.<RowMapper<SocialNewsArticle>>any(), arguments.capture());
        assertEquals(true, sql.getValue().contains("POSITION(? IN LOWER(headline))"));
        assertEquals("santos", arguments.getValue()[1]);
        assertEquals(20, arguments.getValue()[6]);

        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Long.class))).thenReturn(4L);
        assertEquals(4L, repository.countPublishedArticles());
    }

    @Test
    @SuppressWarnings("unchecked")
    void restoreUpdatesOnlyHiddenArticlesAndNeverUnblocksBlockedRows() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SocialNewsRepository repository = new SocialNewsRepository(jdbc, JsonMapper.builder().build());
        when(jdbc.update(anyString(), org.mockito.ArgumentMatchers.<Object[]>any())).thenReturn(1);

        assertEquals(true, repository.restoreHiddenArticle(42));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(sql.capture(), arguments.capture());
        assertEquals(true, sql.getValue().contains("WHERE id = ? AND status = 'HIDDEN'"));
        assertEquals(true, sql.getValue().contains("status = 'PUBLISHED'"));
        assertEquals(42L, arguments.getValue()[0]);
    }

    @Test
    void serializesRefreshRejectionCountsForPostgresJsonbWithoutJackson2() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SocialNewsRepository repository = new SocialNewsRepository(jdbc, JsonMapper.builder().build());

        repository.finishRefresh(UUID.fromString("00000000-0000-0000-0000-000000000001"),
                Instant.parse("2026-11-29T12:00:00Z"), true, false, null,
                4, 2, 1, 3, Map.of("DUPLICATE_STORY", 2, "UNVERIFIED_DATE", 1));

        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(anyString(), arguments.capture());
        Map<?, ?> jsonb = JsonMapper.builder().build().readValue((String) arguments.getValue()[9], Map.class);
        assertEquals(Map.of("DUPLICATE_STORY", 2, "UNVERIFIED_DATE", 1), jsonb);
    }

    @Test
    @SuppressWarnings("unchecked")
    void deserializesRefreshRejectionCountsFromPostgresJsonb() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SocialNewsRepository repository = new SocialNewsRepository(jdbc, JsonMapper.builder().build());
        ResultSet row = mock(ResultSet.class);
        when(row.getString("last_rejection_counts")).thenReturn("{\"UNVERIFIED_DATE\":3}");
        when(row.getString("last_attempt_status")).thenReturn("SUCCEEDED");
        when(row.getBoolean("refresh_running")).thenReturn(false);
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.<RowMapper<SocialNewsRefreshStatus>>any(),
                any(Timestamp.class), any(Timestamp.class), any(Timestamp.class))).thenAnswer(invocation -> {
                    RowMapper<SocialNewsRefreshStatus> mapper = invocation.getArgument(1);
                    return mapper.mapRow(row, 0);
                });

        SocialNewsRefreshStatus status = repository.status(Instant.parse("2026-11-29T12:00:00Z"));

        assertEquals(Map.of("UNVERIFIED_DATE", 3), status.rejectionCounts());
    }
}
