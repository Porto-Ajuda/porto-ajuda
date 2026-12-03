package com.portoajuda.aplicacao_osc.repository;

import java.time.Instant;
import java.util.List;
import java.util.ArrayList;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Bounded, donor-scoped reads of campaign contributions and the verified payment ledger. */
@Repository
public class CampaignDonationReportRepository {
    private final JdbcTemplate jdbc;

    public CampaignDonationReportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isAvailable() {
        Boolean available = jdbc.queryForObject("""
                SELECT to_regclass('public.donation_campaign_contributions') IS NOT NULL
                   AND to_regclass('public.donation_campaign_ledger_entries') IS NOT NULL
                   AND to_regclass('public.donation_campaigns') IS NOT NULL
                   AND to_regclass('public.oscs') IS NOT NULL
                """, Boolean.class);
        return Boolean.TRUE.equals(available);
    }

    public long countForDonor(Integer donorId, Integer year, Integer month, Integer day, String timeZone) {
        var query = filteredQuery("SELECT count(*) FROM donation_campaign_contributions d", donorId, year, month, day, timeZone);
        Long count = jdbc.queryForObject(query.sql(), Long.class, query.arguments().toArray());
        return count == null ? 0 : count;
    }

    public List<CampaignContribution> pageForDonor(Integer donorId, Integer year, Integer month, Integer day,
            String timeZone, int limit, int offset) {
        var query = filteredQuery("""
                SELECT d.id, c.title, o.nome AS ngo_name, d.status, d.created_at,
                       EXISTS (SELECT 1 FROM donation_campaign_ledger_entries confirmed
                                WHERE confirmed.contribution_id=d.id AND confirmed.entry_type='CONFIRMED') AS confirmed,
                       CASE WHEN EXISTS (SELECT 1 FROM donation_campaign_ledger_entries confirmed
                                         WHERE confirmed.contribution_id=d.id AND confirmed.entry_type='CONFIRMED')
                            THEN COALESCE((SELECT sum(l.gross_delta_cents) FROM donation_campaign_ledger_entries l
                                           WHERE l.contribution_id=d.id),0) END AS donor_gross_cents,
                       CASE WHEN EXISTS (SELECT 1 FROM donation_campaign_ledger_entries confirmed
                                         WHERE confirmed.contribution_id=d.id AND confirmed.entry_type='CONFIRMED')
                            THEN COALESCE((SELECT sum(l.net_delta_cents) FROM donation_campaign_ledger_entries l
                                           WHERE l.contribution_id=d.id),0) END AS ngo_net_cents
                  FROM donation_campaign_contributions d
                  JOIN donation_campaigns c ON c.id=d.campaign_id
                  JOIN oscs o ON o.id=c.osc_id
                """, donorId, year, month, day, timeZone);
        var args = new ArrayList<>(query.arguments());
        args.add(limit);
        args.add(offset);
        return jdbc.query(query.sql() + " ORDER BY d.created_at DESC, d.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> new CampaignContribution(rs.getLong("id"), rs.getString("title"),
                rs.getString("ngo_name"), rs.getString("status"), rs.getTimestamp("created_at").toInstant(),
                rs.getBoolean("confirmed"), nullableLong(rs, "donor_gross_cents"), nullableLong(rs, "ngo_net_cents")),
                args.toArray());
    }

    private static FilteredQuery filteredQuery(String base, Integer donorId, Integer year, Integer month,
            Integer day, String timeZone) {
        StringBuilder sql = new StringBuilder(base).append(" WHERE d.donor_id=?");
        List<Object> args = new ArrayList<>();
        args.add(donorId);
        if (year != null) { sql.append(" AND EXTRACT(YEAR FROM d.created_at AT TIME ZONE ?) = ?"); args.add(timeZone); args.add(year); }
        if (month != null) { sql.append(" AND EXTRACT(MONTH FROM d.created_at AT TIME ZONE ?) = ?"); args.add(timeZone); args.add(month); }
        if (day != null) { sql.append(" AND EXTRACT(DAY FROM d.created_at AT TIME ZONE ?) = ?"); args.add(timeZone); args.add(day); }
        return new FilteredQuery(sql.toString(), args);
    }

    private static Long nullableLong(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private record FilteredQuery(String sql, List<Object> arguments) { }

    public record CampaignContribution(long id, String title, String ngoName, String status, Instant createdAt,
            boolean confirmed, Long donorGrossAmountCents, Long ngoNetAmountCents) { }
}
