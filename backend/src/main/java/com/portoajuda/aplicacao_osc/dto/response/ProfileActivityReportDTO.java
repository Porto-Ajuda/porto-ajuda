package com.portoajuda.aplicacao_osc.dto.response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Authenticated user's complete, filter-scoped activity report data. Monetary values are integer BRL cents. */
public record ProfileActivityReportDTO(
        Filters filters,
        Completeness completeness,
        Statistics statistics,
        List<Activity> activities) {

    public record Filters(String activityType, Integer year, Integer month, Integer day, String timeZone) { }

    public record Completeness(
            boolean activitiesComplete,
            String campaignDonationHistory,
            String directDonationHistory,
            String crossChannelDonationTotal,
            String note) { }

    public record Statistics(
            long activitiesCount,
            Map<String, Long> applicationsByStatus,
            long completedApplications,
            long completedVolunteerDurationMinutes,
            boolean volunteerDurationComplete,
            List<MonthlyVolunteering> monthlyVolunteering,
            List<MonthlyCampaignDonations> monthlyCampaignDonations,
            List<CampaignDonationsByNgo> campaignDonationsByNgo,
            DonationStatistics donations) { }

    public record MonthlyVolunteering(String month, long applications, long completedApplications,
            long completedDurationMinutes) { }

    public record MonthlyCampaignDonations(String month, long confirmedDonations,
            long grossAmountCents, long ngoNetAmountCents) { }

    public record CampaignDonationsByNgo(String ngoName, long confirmedDonations,
            long grossAmountCents, long ngoNetAmountCents) { }

    public record DonationStatistics(
            String applicability,
            Long campaignContributionRecords,
            Long confirmedCampaignDonations,
            Long confirmedGrossAmountCents,
            Long confirmedNgoNetAmountCents,
            String crossChannelTotalStatus) { }

    public record Activity(
            String type,
            Long applicationId,
            Long contributionId,
            String opportunity,
            String ngoName,
            LocalDate applicationDate,
            Instant contributionCreatedAt,
            String status,
            LocalDate completionDate,
            Long volunteerDurationMinutes,
            Boolean certificateAvailable,
            String certificateEndpoint,
            Boolean paymentConfirmed,
            Long donorGrossAmountCents,
            Long ngoNetAmountCents) { }
}
