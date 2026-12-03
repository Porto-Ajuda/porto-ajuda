package com.portoajuda.aplicacao_osc.repository;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@SuppressWarnings({ "rawtypes", "unchecked" })
@ExtendWith(MockitoExtension.class)
class ContentReportJdbcRepositoryTest {
    @Mock JdbcTemplate jdbc;
    private ContentReportJdbcRepository repository;

    @BeforeEach void setUp() {
        repository = new ContentReportJdbcRepository(jdbc);
    }

    @Test void pendingGeneralQueueUsesAllPendingTargetsWithoutAnAdministratorAssignmentFilter() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        assertTrue(repository.queue(null, "PENDING", 48, 24, 24, 25, 50).isEmpty());

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), any(RowMapper.class), arguments.capture());
        assertTrue(sql.getValue().contains("WHERE r.status='PENDING'"));
        assertTrue(sql.getValue().contains("GROUP BY r.target_type, r.target_id, r.content_kind"));
        assertTrue(sql.getValue().contains("LIMIT ? OFFSET ?"));
        assertTrue(!sql.getValue().contains("assigned_admin"));
        assertTrue(!sql.getValue().contains("admin_user_id"));
        assertArrayEquals(new Object[] { 48, 24, 24, 25, 50 }, arguments.getValue());
    }

    @Test void requestedTypesAndReviewStatesUseTheExpectedQueueViewsAndPagination() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        repository.queue("POST", "PENDING", 48, 24, 24, 25, 0);
        repository.queue("OSC", "ACTIVE", 48, 24, 24, 25, 25);
        repository.queue("CAMPAIGN", "RESOLVED", 48, 24, 24, 25, 50);

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc, org.mockito.Mockito.times(3)).query(sql.capture(), any(RowMapper.class), arguments.capture());
        assertTrue(sql.getAllValues().get(0).contains("r.target_type = ?"));
        assertTrue(sql.getAllValues().get(1).contains("FROM public.content_moderation_blocks b"));
        assertTrue(sql.getAllValues().get(2).contains("WHERE r.status<>'PENDING'"));
        assertArrayEquals(new Object[] { 48, 24, 24, "POST", 25, 0 }, arguments.getAllValues().get(0));
        assertArrayEquals(new Object[] { 48, 24, 24, "OSC", 25, 25 }, arguments.getAllValues().get(1));
        assertArrayEquals(new Object[] { "CAMPAIGN", 25, 50 }, arguments.getAllValues().get(2));
    }
}
