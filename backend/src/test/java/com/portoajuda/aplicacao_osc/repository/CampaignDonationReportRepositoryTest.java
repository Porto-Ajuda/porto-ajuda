package com.portoajuda.aplicacao_osc.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

class CampaignDonationReportRepositoryTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CampaignDonationReportRepository repository = new CampaignDonationReportRepository(jdbc);

    @Test void everyReadIsDonorScopedAndUsesAllCalendarComponentsAndBoundedPages() {
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());
        var rows = repository.pageForDonor(41, 2026, 1, 1, "America/Sao_Paulo", 250, 500);
        assertTrue(rows.isEmpty());

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<RowMapper<?>> mapper = ArgumentCaptor.forClass(RowMapper.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), mapper.capture(), args.capture());
        assertTrue(sql.getValue().contains("WHERE d.donor_id=?"));
        assertTrue(sql.getValue().contains("EXTRACT(YEAR FROM d.created_at AT TIME ZONE ?) = ?"));
        assertTrue(sql.getValue().contains("EXTRACT(MONTH FROM d.created_at AT TIME ZONE ?) = ?"));
        assertTrue(sql.getValue().contains("EXTRACT(DAY FROM d.created_at AT TIME ZONE ?) = ?"));
        assertTrue(sql.getValue().contains("LIMIT ? OFFSET ?"));
        assertTrue(sql.getValue().contains("sum(l.gross_delta_cents)"));
        assertTrue(sql.getValue().contains("sum(l.net_delta_cents)"));
        assertTrue(sql.getValue().contains("entry_type='CONFIRMED'"));
        assertArrayEquals(new Object[]{41, "America/Sao_Paulo", 2026, "America/Sao_Paulo", 1,
                "America/Sao_Paulo", 1, 250, 500}, args.getValue());
    }

    @Test void calendarMonthAndDayWithoutYearAreStillAppliedInTheSelectedZone() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        assertEquals(0L, repository.countForDonor(41, null, 2, 29, "UTC"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForObject(sql.capture(), eq(Long.class), args.capture());
        assertFalse(sql.getValue().contains("EXTRACT(YEAR"));
        assertTrue(sql.getValue().contains("EXTRACT(MONTH FROM d.created_at AT TIME ZONE ?) = ?"));
        assertTrue(sql.getValue().contains("EXTRACT(DAY FROM d.created_at AT TIME ZONE ?) = ?"));
        assertArrayEquals(new Object[]{41, "UTC", 2, "UTC", 29}, args.getValue());
    }
}
