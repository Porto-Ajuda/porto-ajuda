package com.portoajuda.aplicacao_osc.service;

import com.portoajuda.aplicacao_osc.dto.response.CandidaturaUsuarioDTO;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO;
import com.portoajuda.aplicacao_osc.entity.CandidaturasVoluntariado;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.enums.StatusCandidatura;
import com.portoajuda.aplicacao_osc.repository.CampaignDonationReportRepository;
import com.portoajuda.aplicacao_osc.repository.CandidaturasVoluntariadoRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfileActivityReportService {
    public static final int READ_PAGE_SIZE = 250;
    public static final long MAX_REPORT_RECORDS = 10_000;
    public static final String DEFAULT_TIME_ZONE = "America/Sao_Paulo";

    private final CandidaturasVoluntariadoRepository applications;
    private final CampaignDonationReportRepository donations;

    public ProfileActivityReportService(CandidaturasVoluntariadoRepository applications,
            CampaignDonationReportRepository donations) {
        this.applications = applications;
        this.donations = donations;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ProfileActivityReportDTO generate(Usuario authenticatedUser, Filter filter) {
        if (authenticatedUser == null || authenticatedUser.getId() == null || !authenticatedUser.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticação necessária.");
        }
        Filter safeFilter = filter == null ? Filter.defaults() : filter.validated();
        boolean includeVolunteering = safeFilter.activityType() != ActivityType.DONATIONS;
        boolean includeDonations = safeFilter.activityType() != ActivityType.VOLUNTEERING;
        List<ProfileActivityReportDTO.Activity> records = new ArrayList<>();
        EnumMap<StatusCandidatura, Long> statuses = new EnumMap<>(StatusCandidatura.class);
        for (StatusCandidatura status : StatusCandidatura.values()) statuses.put(status, 0L);
        Map<YearMonth, MutableMonth> monthly = new java.util.TreeMap<>();
        Map<YearMonth, MutableCampaignMonth> monthlyCampaigns = new java.util.TreeMap<>();
        Map<String, MutableCampaignNgo> campaignsByNgo = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        long completed = 0;
        long durationMinutes = 0;
        boolean durationComplete = true;

        long applicationCount = includeVolunteering
                ? applications.buscarHistoricoDoUsuario(authenticatedUser.getId(), safeFilter.year(), safeFilter.month(),
                        safeFilter.day(), PageRequest.of(0, 1)).getTotalElements()
                : 0;
        boolean campaignAvailable = !includeDonations || donations.isAvailable();
        long contributionCount = includeDonations && campaignAvailable
                ? donations.countForDonor(authenticatedUser.getId(), safeFilter.year(), safeFilter.month(),
                        safeFilter.day(), safeFilter.zoneId().getId())
                : 0;
        if (applicationCount > MAX_REPORT_RECORDS || contributionCount > MAX_REPORT_RECORDS - applicationCount) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "O relatório excede o limite de 10.000 atividades. Refine os filtros para continuar.");
        }

        if (includeVolunteering) {
            int pageNumber = 0;
            Page<CandidaturasVoluntariado> page;
            do {
                page = applications.buscarHistoricoDoUsuario(authenticatedUser.getId(), safeFilter.year(), safeFilter.month(),
                        safeFilter.day(), PageRequest.of(pageNumber++, READ_PAGE_SIZE));
                for (CandidaturasVoluntariado application : page.getContent()) {
                    CandidaturaUsuarioDTO item = CandidaturaUsuarioDTO.from(application);
                    statuses.compute(item.status(), (key, value) -> value + 1);
                    Long itemMinutes = null;
                    if (item.status() == StatusCandidatura.CONCLUIDA) {
                        completed++;
                        if (item.horasRealizadas() == null) durationComplete = false;
                        else {
                            itemMinutes = VolunteerDuration.toMinutes(item.horasRealizadas());
                            durationMinutes = Math.addExact(durationMinutes, itemMinutes);
                        }
                    }
                    if (item.dataCandidatura() != null) {
                        MutableMonth aggregate = monthly.computeIfAbsent(YearMonth.from(item.dataCandidatura()), ignored -> new MutableMonth());
                        aggregate.applications++;
                        if (item.status() == StatusCandidatura.CONCLUIDA) {
                            aggregate.completed++;
                            if (itemMinutes != null) aggregate.durationMinutes = Math.addExact(aggregate.durationMinutes, itemMinutes);
                        }
                    }
                    records.add(new ProfileActivityReportDTO.Activity("voluntariado", item.id().longValue(), null,
                            item.tituloOportunidade(), item.nomeOsc(), item.dataCandidatura(), null,
                            item.status().name(), item.dataConclusao(), itemMinutes,
                            item.certificadoDisponivel(), item.certificadoDisponivel()
                                    ? "/pages/certificado.html?candidaturaId=" + item.id() : null,
                            null, null, null));
                }
            } while (page.hasNext());
        }

        long confirmedCount = 0;
        long grossCents = 0;
        long ngoNetCents = 0;
        if (includeDonations && campaignAvailable) {
            int offset = 0;
            List<CampaignDonationReportRepository.CampaignContribution> batch;
            do {
                batch = donations.pageForDonor(authenticatedUser.getId(), safeFilter.year(), safeFilter.month(),
                        safeFilter.day(), safeFilter.zoneId().getId(), READ_PAGE_SIZE, offset);
                offset += batch.size();
                for (var contribution : batch) {
                    if (contribution.confirmed()) {
                        confirmedCount++;
                        grossCents = Math.addExact(grossCents, contribution.donorGrossAmountCents());
                        ngoNetCents = Math.addExact(ngoNetCents, contribution.ngoNetAmountCents());
                        YearMonth contributionMonth = YearMonth.from(contribution.createdAt().atZone(safeFilter.zoneId()));
                        MutableCampaignMonth month = monthlyCampaigns.computeIfAbsent(contributionMonth,
                                ignored -> new MutableCampaignMonth());
                        month.confirmed++;
                        month.grossCents = Math.addExact(month.grossCents, contribution.donorGrossAmountCents());
                        month.ngoNetCents = Math.addExact(month.ngoNetCents, contribution.ngoNetAmountCents());
                        String ngoName = contribution.ngoName() == null || contribution.ngoName().isBlank()
                                ? "ONG não informada" : contribution.ngoName().trim();
                        MutableCampaignNgo ngo = campaignsByNgo.computeIfAbsent(ngoName,
                                ignored -> new MutableCampaignNgo());
                        ngo.confirmed++;
                        ngo.grossCents = Math.addExact(ngo.grossCents, contribution.donorGrossAmountCents());
                        ngo.ngoNetCents = Math.addExact(ngo.ngoNetCents, contribution.ngoNetAmountCents());
                    }
                    records.add(new ProfileActivityReportDTO.Activity("doacao", null, contribution.id(),
                            contribution.title(), contribution.ngoName(), null, contribution.createdAt(),
                            contribution.status(), null, null, null, null, contribution.confirmed(),
                            contribution.donorGrossAmountCents(), contribution.ngoNetAmountCents()));
                }
            } while (batch.size() == READ_PAGE_SIZE);
        }

        Comparator<ProfileActivityReportDTO.Activity> chronology = Comparator
                .comparing((ProfileActivityReportDTO.Activity activity) -> eventInstant(activity, safeFilter.zoneId()),
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ProfileActivityReportDTO.Activity::applicationId,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ProfileActivityReportDTO.Activity::contributionId,
                        Comparator.nullsLast(Comparator.reverseOrder()));
        records.sort(chronology);

        boolean financialApplicable = includeDonations;
        String donationApplicability = financialApplicable ? "APPLICABLE" : "NOT_APPLICABLE";
        Long grossAmount = financialApplicable && campaignAvailable ? grossCents : null;
        Long netAmount = financialApplicable && campaignAvailable ? ngoNetCents : null;
        Long campaignRecords = financialApplicable && campaignAvailable ? contributionCount : null;
        Long confirmedCampaigns = financialApplicable && campaignAvailable ? confirmedCount : null;
        String campaignStatus = !financialApplicable ? "NOT_APPLICABLE" : campaignAvailable ? "AVAILABLE" : "UNAVAILABLE";
        String crossChannelStatus = financialApplicable ? "UNAVAILABLE_DIRECT_DONATIONS_UNLINKED" : "NOT_APPLICABLE";
        boolean allActivitiesComplete = (!includeVolunteering || applicationCount == records.stream().filter(r -> "voluntariado".equals(r.type())).count())
                && (!includeDonations || campaignAvailable);
        var donationStats = new ProfileActivityReportDTO.DonationStatistics(donationApplicability,
                campaignRecords, confirmedCampaigns,
                grossAmount, netAmount, crossChannelStatus);
        var statistics = new ProfileActivityReportDTO.Statistics(records.size(), statusCounts(statuses), completed,
                durationMinutes, durationComplete, monthly.entrySet().stream().map(entry ->
                        new ProfileActivityReportDTO.MonthlyVolunteering(entry.getKey().toString(),
                                entry.getValue().applications, entry.getValue().completed, entry.getValue().durationMinutes)).toList(),
                monthlyCampaigns.entrySet().stream().map(entry ->
                        new ProfileActivityReportDTO.MonthlyCampaignDonations(entry.getKey().toString(),
                                entry.getValue().confirmed, entry.getValue().grossCents, entry.getValue().ngoNetCents)).toList(),
                campaignsByNgo.entrySet().stream().map(entry ->
                        new ProfileActivityReportDTO.CampaignDonationsByNgo(entry.getKey(), entry.getValue().confirmed,
                                entry.getValue().grossCents, entry.getValue().ngoNetCents)).toList(),
                donationStats);
        var completeness = new ProfileActivityReportDTO.Completeness(allActivitiesComplete,
                campaignStatus, financialApplicable ? "UNAVAILABLE" : "NOT_APPLICABLE",
                financialApplicable ? "UNAVAILABLE" : "NOT_APPLICABLE",
                financialApplicable
                        ? "O total de vaquinhas usa o ledger Stripe confirmado e ajusta estornos e disputas. Doações diretas não são vinculadas à conta; o total entre canais está indisponível."
                        : "Indicadores financeiros não se aplicam ao filtro de voluntariado.");
        return new ProfileActivityReportDTO(new ProfileActivityReportDTO.Filters(safeFilter.activityType().apiValue(),
                safeFilter.year(), safeFilter.month(), safeFilter.day(), safeFilter.zoneId().getId()),
                completeness, statistics, List.copyOf(records));
    }

    private static Map<String, Long> statusCounts(EnumMap<StatusCandidatura, Long> statuses) {
        Map<String, Long> result = new LinkedHashMap<>();
        statuses.forEach((status, count) -> result.put(status.name(), count));
        return result;
    }

    private static Instant eventInstant(ProfileActivityReportDTO.Activity activity, ZoneId zone) {
        if (activity.contributionCreatedAt() != null) return activity.contributionCreatedAt();
        return activity.applicationDate() == null ? null : activity.applicationDate().atStartOfDay(zone).toInstant();
    }

    private static final class MutableMonth {
        private long applications;
        private long completed;
        private long durationMinutes;
    }

    private static final class MutableCampaignMonth {
        private long confirmed;
        private long grossCents;
        private long ngoNetCents;
    }

    private static final class MutableCampaignNgo {
        private long confirmed;
        private long grossCents;
        private long ngoNetCents;
    }

    public record Filter(ActivityType activityType, Integer year, Integer month, Integer day, ZoneId zoneId) {
        public static Filter defaults() { return new Filter(ActivityType.ALL, null, null, null, ZoneId.of(DEFAULT_TIME_ZONE)); }

        public Filter validated() {
            ActivityType type = activityType == null ? ActivityType.ALL : activityType;
            if (year != null && (year < 1900 || year > 9999)) throw badFilter("Ano inválido.");
            if (month != null && (month < 1 || month > 12)) throw badFilter("Mês inválido.");
            if (day != null && (day < 1 || day > 31)) throw badFilter("Dia inválido.");
            if (year != null && month != null) {
                try { LocalDate.of(year, month, day == null ? 1 : day); }
                catch (DateTimeException invalid) { throw badFilter("A combinação de ano, mês e dia é inválida."); }
            } else if (month != null && day != null) {
                try { LocalDate.of(2000, month, day); }
                catch (DateTimeException invalid) { throw badFilter("A combinação de mês e dia é inválida."); }
            }
            ZoneId zone = zoneId == null ? ZoneId.of(DEFAULT_TIME_ZONE) : zoneId;
            return new Filter(type, year, month, day, zone);
        }

        public LocalDate startDate() {
            if (year == null) return null;
            if (month == null) return LocalDate.of(year, 1, 1);
            return LocalDate.of(year, month, day == null ? 1 : day);
        }

        public LocalDate endExclusiveDate() {
            LocalDate start = startDate();
            if (start == null) return null;
            if (day != null) return start.plusDays(1);
            if (month != null) return start.plusMonths(1);
            return start.plusYears(1);
        }
    }

    public enum ActivityType {
        ALL("tudo"), VOLUNTEERING("voluntariado"), DONATIONS("doacao");
        private final String apiValue;
        ActivityType(String apiValue) { this.apiValue = apiValue; }
        public String apiValue() { return apiValue; }
        public static ActivityType parse(String value) {
            if (value == null || value.isBlank() || "tudo".equalsIgnoreCase(value) || "all".equalsIgnoreCase(value)) return ALL;
            if ("voluntariado".equalsIgnoreCase(value) || "volunteering".equalsIgnoreCase(value)) return VOLUNTEERING;
            if ("doacao".equalsIgnoreCase(value) || "doações".equalsIgnoreCase(value) || "donations".equalsIgnoreCase(value)) return DONATIONS;
            throw badFilter("Tipo de atividade inválido.");
        }
    }

    private static ResponseStatusException badFilter(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
