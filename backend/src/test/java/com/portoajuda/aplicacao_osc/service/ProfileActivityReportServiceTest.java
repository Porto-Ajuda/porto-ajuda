package com.portoajuda.aplicacao_osc.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO;
import com.portoajuda.aplicacao_osc.entity.CandidaturasVoluntariado;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.enums.StatusCandidatura;
import com.portoajuda.aplicacao_osc.repository.CampaignDonationReportRepository;
import com.portoajuda.aplicacao_osc.repository.CandidaturasVoluntariadoRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ProfileActivityReportServiceTest {
    private final CandidaturasVoluntariadoRepository applications = mock(CandidaturasVoluntariadoRepository.class);
    private final CampaignDonationReportRepository donations = mock(CampaignDonationReportRepository.class);
    private final ProfileActivityReportService service = new ProfileActivityReportService(applications, donations);
    private final Usuario user = mock(Usuario.class);

    @BeforeEach void setUp() {
        when(user.getId()).thenReturn(41);
        when(user.isEnabled()).thenReturn(true);
        when(donations.isAvailable()).thenReturn(true);
        when(donations.countForDonor(anyInt(), nullable(Integer.class), nullable(Integer.class), nullable(Integer.class), anyString())).thenReturn(0L);
        when(donations.pageForDonor(anyInt(), nullable(Integer.class), nullable(Integer.class), nullable(Integer.class), anyString(), anyInt(), anyInt())).thenReturn(List.of());
        when(applications.buscarHistoricoDoUsuario(anyInt(), nullable(Integer.class), nullable(Integer.class), nullable(Integer.class), any(Pageable.class)))
                .thenAnswer(invocation -> Page.empty(invocation.getArgument(4)));
    }

    @Test void unauthenticatedOrDisabledUsersCannotGenerateReports() {
        var unauthenticated = assertThrows(ResponseStatusException.class,
                () -> service.generate(null, ProfileActivityReportService.Filter.defaults()));
        assertEquals(HttpStatus.UNAUTHORIZED, unauthenticated.getStatusCode());
        when(user.isEnabled()).thenReturn(false);
        assertEquals(HttpStatus.UNAUTHORIZED, assertThrows(ResponseStatusException.class,
                () -> service.generate(user, ProfileActivityReportService.Filter.defaults())).getStatusCode());
        verifyNoInteractions(applications, donations);
    }

    @Test void appliesEveryTypeAndCalendarFilterCombinationIndependently() {
        var cases = List.of(
                new Object[]{"tudo", null, null, null},
                new Object[]{"voluntariado", 2026, null, null},
                new Object[]{"doacao", 2026, 2, null},
                new Object[]{"all", 2026, 2, 3},
                new Object[]{"volunteering", null, 2, null},
                new Object[]{"donations", null, 2, null},
                new Object[]{"donations", null, null, 3},
                new Object[]{"all", 2024, 2, 29});
        for (Object[] values : cases) {
            var filter = new ProfileActivityReportService.Filter(
                    ProfileActivityReportService.ActivityType.parse((String) values[0]),
                    (Integer) values[1], (Integer) values[2], (Integer) values[3], ZoneId.of("America/Sao_Paulo"));
            assertNotNull(service.generate(user, filter));
        }
        verify(applications, atLeastOnce()).buscarHistoricoDoUsuario(eq(41), eq(2026), eq(2), eq(3), any(Pageable.class));
        verify(donations, atLeastOnce()).countForDonor(eq(41), eq(2026), eq(2), eq(3), eq("America/Sao_Paulo"));
        verify(donations, atLeastOnce()).countForDonor(eq(41), isNull(), eq(2), isNull(), eq("America/Sao_Paulo"));
    }

    @Test void enforcesCalendarRangesAndRejectsImpossibleBoundaries() {
        var leapDay = new ProfileActivityReportService.Filter(ProfileActivityReportService.ActivityType.ALL,
                2024, 2, 29, ZoneId.of("UTC")).validated();
        assertEquals(LocalDate.of(2024, 2, 29), leapDay.startDate());
        assertEquals(LocalDate.of(2024, 3, 1), leapDay.endExclusiveDate());
        var month = new ProfileActivityReportService.Filter(ProfileActivityReportService.ActivityType.ALL,
                2026, 2, null, ZoneId.of("UTC")).validated();
        assertEquals(LocalDate.of(2026, 3, 1), month.endExclusiveDate());
        assertThrows(ResponseStatusException.class, () -> new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.ALL, 2025, 2, 29, ZoneId.of("UTC")).validated());
        assertThrows(ResponseStatusException.class, () -> new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.ALL, null, 13, null, ZoneId.of("UTC")).validated());
        assertThrows(ResponseStatusException.class, () -> new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.ALL, null, 4, 31, ZoneId.of("UTC")).validated());
    }

    @Test void donationCalendarPredicatesUseTheRequestedTimezoneAtDateBoundaries() {
        var report = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.DONATIONS, 2026, 1, 1, ZoneId.of("America/Sao_Paulo")));
        assertEquals("America/Sao_Paulo", report.filters().timeZone());
        verify(donations).countForDonor(41, 2026, 1, 1, "America/Sao_Paulo");
        verify(donations).pageForDonor(41, 2026, 1, 1, "America/Sao_Paulo", 250, 0);
        verify(applications, never()).buscarHistoricoDoUsuario(anyInt(), any(), any(), any(), any(Pageable.class));
    }

    @Test void readsEveryMatchingApplicationInBoundedPagesAndAggregatesMinutesAndStatuses() {
        List<CandidaturasVoluntariado> firstPage = new ArrayList<>();
        for (int i = 0; i < ProfileActivityReportService.READ_PAGE_SIZE; i++) {
            firstPage.add(application(i + 1, StatusCandidatura.PENDENTE, LocalDate.of(2026, 5, 10), null, null));
        }
        var second = application(251, StatusCandidatura.CONCLUIDA, LocalDate.of(2026, 5, 11),
                LocalDate.of(2026, 5, 12), new BigDecimal("1.25"));
        when(applications.buscarHistoricoDoUsuario(eq(41), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenAnswer(invocation -> {
                    Pageable pageable = invocation.getArgument(4);
                    if (pageable.getPageSize() == 1) return new PageImpl<>(List.of(), pageable, 251);
                    return pageable.getPageNumber() == 0
                            ? new PageImpl<>(firstPage, pageable, 251)
                            : new PageImpl<>(List.of(second), pageable, 251);
                });

        var report = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.VOLUNTEERING, null, null, null, ZoneId.of("UTC")));
        assertEquals(251, report.activities().size());
        assertEquals(251, report.statistics().activitiesCount());
        assertEquals(250L, report.statistics().applicationsByStatus().get("PENDENTE"));
        assertEquals(1L, report.statistics().completedApplications());
        assertEquals(75L, report.statistics().completedVolunteerDurationMinutes());
        assertEquals(1, report.statistics().monthlyVolunteering().size());
        assertEquals(251L, report.statistics().monthlyVolunteering().getFirst().applications());
        assertTrue(report.statistics().volunteerDurationComplete());
        assertEquals("/pages/certificado.html?candidaturaId=251",
                report.activities().stream().filter(a -> a.applicationId() != null && a.applicationId() == 251L)
                        .findFirst().orElseThrow().certificateEndpoint());
        verify(applications, atLeast(3)).buscarHistoricoDoUsuario(eq(41), isNull(), isNull(), isNull(), any(Pageable.class));
    }

    @Test void readsCampaignContributionsBeyondTheLegacyHundredRecordLimit() {
        var firstPage = new ArrayList<CampaignDonationReportRepository.CampaignContribution>();
        for (int i = 1; i <= ProfileActivityReportService.READ_PAGE_SIZE; i++) {
            firstPage.add(new CampaignDonationReportRepository.CampaignContribution(i, "Campanha", "ONG", "SUCCEEDED",
                    Instant.parse("2026-01-01T00:00:00Z").plusSeconds(i), true, 100L, 80L));
        }
        var last = new CampaignDonationReportRepository.CampaignContribution(251, "Campanha", "ONG", "SUCCEEDED",
                Instant.parse("2026-01-02T00:00:00Z"), true, 100L, 80L);
        when(donations.countForDonor(41, null, null, null, "UTC")).thenReturn(251L);
        when(donations.pageForDonor(41, null, null, null, "UTC", 250, 0)).thenReturn(firstPage);
        when(donations.pageForDonor(41, null, null, null, "UTC", 250, 250)).thenReturn(List.of(last));

        var report = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.DONATIONS, null, null, null, ZoneId.of("UTC")));
        assertEquals(251, report.activities().size());
        assertEquals(251L, report.statistics().donations().confirmedCampaignDonations());
        assertEquals(25_100L, report.statistics().donations().confirmedGrossAmountCents());
        verify(donations).pageForDonor(41, null, null, null, "UTC", 250, 0);
        verify(donations).pageForDonor(41, null, null, null, "UTC", 250, 250);
    }

    @Test void rejectsOversizedReportsInsteadOfReturningSilentlyTruncatedData() {
        when(applications.buscarHistoricoDoUsuario(anyInt(), nullable(Integer.class), nullable(Integer.class), nullable(Integer.class), any(Pageable.class)))
                .thenAnswer(invocation -> new PageImpl<>(List.of(), invocation.getArgument(4), 10_001));
        var error = assertThrows(ResponseStatusException.class,
                () -> service.generate(user, ProfileActivityReportService.Filter.defaults()));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.getStatusCode());
        verify(applications, times(1)).buscarHistoricoDoUsuario(anyInt(), nullable(Integer.class), nullable(Integer.class), nullable(Integer.class), any(Pageable.class));
    }

    @Test void countsOnlyLedgerConfirmedCampaignPaymentsAndUsesExactCentsAfterRefundAndDisputeAdjustments() {
        var rows = List.of(
                new CampaignDonationReportRepository.CampaignContribution(1, "Parcial", "ONG A", "PARTIALLY_REFUNDED",
                        Instant.parse("2026-01-01T02:00:00Z"), true, 7_501L, 6_201L),
                new CampaignDonationReportRepository.CampaignContribution(2, "Pendente", "ONG B", "PENDING",
                        Instant.parse("2026-01-01T03:00:00Z"), false, null, null),
                new CampaignDonationReportRepository.CampaignContribution(3, "Estornada", "ONG C", "REFUNDED",
                        Instant.parse("2026-01-01T04:00:00Z"), true, 0L, 0L),
                new CampaignDonationReportRepository.CampaignContribution(4, "Disputa", "ONG D", "DISPUTED",
                        Instant.parse("2026-01-01T05:00:00Z"), true, 0L, 0L));
        when(donations.countForDonor(41, null, null, null, "America/Sao_Paulo")).thenReturn(4L);
        when(donations.pageForDonor(41, null, null, null, "America/Sao_Paulo", 250, 0)).thenReturn(rows);

        var report = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.DONATIONS, null, null, null,
                ZoneId.of("America/Sao_Paulo")));
        var stats = report.statistics().donations();
        assertEquals(4, stats.campaignContributionRecords());
        assertEquals(3, stats.confirmedCampaignDonations());
        assertEquals(7_501L, stats.confirmedGrossAmountCents());
        assertEquals(6_201L, stats.confirmedNgoNetAmountCents());
        assertEquals(4, report.statistics().activitiesCount());
        assertEquals("UNAVAILABLE_DIRECT_DONATIONS_UNLINKED", stats.crossChannelTotalStatus());
        assertEquals("UNAVAILABLE", report.completeness().directDonationHistory());
        assertEquals("UNAVAILABLE", report.completeness().crossChannelDonationTotal());
        assertEquals(3L, report.statistics().monthlyCampaignDonations().stream()
                .mapToLong(ProfileActivityReportDTO.MonthlyCampaignDonations::confirmedDonations).sum());
        assertEquals(7_501L, report.statistics().monthlyCampaignDonations().stream()
                .mapToLong(ProfileActivityReportDTO.MonthlyCampaignDonations::grossAmountCents).sum());
        assertEquals(6_201L, report.statistics().monthlyCampaignDonations().stream()
                .mapToLong(ProfileActivityReportDTO.MonthlyCampaignDonations::ngoNetAmountCents).sum());
        assertEquals(3, report.statistics().campaignDonationsByNgo().size());
        assertFalse(report.statistics().campaignDonationsByNgo().stream().anyMatch(ngo -> "ONG B".equals(ngo.ngoName())));
        assertNull(report.activities().stream().filter(a -> a.contributionId() == 2L).findFirst().orElseThrow().donorGrossAmountCents());
    }

    @Test void distinguishesZeroConfirmedCampaignDonationsFromUnavailableDirectHistory() {
        var report = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.DONATIONS, null, null, null, ZoneId.of("UTC")));
        assertEquals(0L, report.statistics().donations().confirmedCampaignDonations());
        assertEquals(0L, report.statistics().donations().confirmedGrossAmountCents());
        assertEquals("UNAVAILABLE", report.completeness().directDonationHistory());
        assertEquals("UNAVAILABLE_DIRECT_DONATIONS_UNLINKED", report.statistics().donations().crossChannelTotalStatus());
    }

    @Test void unavailableCampaignSourceIsNotReportedAsZero() {
        when(donations.isAvailable()).thenReturn(false);
        var report = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.DONATIONS, null, null, null, ZoneId.of("UTC")));
        assertEquals("UNAVAILABLE", report.completeness().campaignDonationHistory());
        assertFalse(report.completeness().activitiesComplete());
        assertNull(report.statistics().donations().campaignContributionRecords());
        assertNull(report.statistics().donations().confirmedCampaignDonations());
        assertNull(report.statistics().donations().confirmedGrossAmountCents());
        verify(donations, never()).countForDonor(anyInt(), any(), any(), any(), anyString());
    }

    @Test void excludesFinancialIndicatorsForVolunteeringOnlyAndSeparatesDonationRows() {
        var volunteering = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.VOLUNTEERING, null, null, null, ZoneId.of("UTC")));
        assertEquals("NOT_APPLICABLE", volunteering.statistics().donations().applicability());
        assertNull(volunteering.statistics().donations().confirmedGrossAmountCents());
        verifyNoInteractions(donations);

        var donationsOnly = service.generate(user, new ProfileActivityReportService.Filter(
                ProfileActivityReportService.ActivityType.DONATIONS, null, null, null, ZoneId.of("UTC")));
        assertTrue(donationsOnly.statistics().applicationsByStatus().values().stream().allMatch(n -> n == 0));
        assertTrue(donationsOnly.statistics().monthlyVolunteering().isEmpty());
    }

    @Test void emptyResultsAreCompleteAndKnownCampaignZeroIsNotUnavailable() {
        var report = service.generate(user, ProfileActivityReportService.Filter.defaults());
        assertTrue(report.activities().isEmpty());
        assertEquals(0L, report.statistics().activitiesCount());
        assertTrue(report.completeness().activitiesComplete());
        assertEquals(0L, report.statistics().donations().confirmedGrossAmountCents());
        assertEquals("UNAVAILABLE", report.completeness().directDonationHistory());
    }

    private static CandidaturasVoluntariado application(int id, StatusCandidatura status, LocalDate applicationDate,
            LocalDate completionDate, BigDecimal hours) {
        var application = mock(CandidaturasVoluntariado.class);
        var vacancy = mock(com.portoajuda.aplicacao_osc.entity.Vaga.class);
        var post = mock(com.portoajuda.aplicacao_osc.entity.Post.class);
        var ngo = mock(com.portoajuda.aplicacao_osc.entity.Osc.class);
        when(application.getId()).thenReturn(id);
        when(application.getVaga()).thenReturn(vacancy);
        when(application.getStatus()).thenReturn(status);
        when(application.getDataCandidatura()).thenReturn(applicationDate);
        when(application.getDataConclusao()).thenReturn(completionDate);
        when(application.getHorasRealizadas()).thenReturn(hours);
        when(application.getCertificadoObjectKey()).thenReturn(status == StatusCandidatura.CONCLUIDA ? "private/key.pdf" : null);
        when(vacancy.getPost()).thenReturn(post);
        when(vacancy.getId()).thenReturn(id);
        when(post.getOsc()).thenReturn(ngo);
        when(post.getTitulo()).thenReturn("Atividade " + id);
        when(ngo.getNome()).thenReturn("ONG de teste");
        return application;
    }
}
