package com.portoajuda.aplicacao_osc.service;

import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.text.NumberFormat;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.ToLongFunction;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Renders an authenticated profile history DTO into a vector-first, multi-page PDF. */
@Service
public class ProfileActivityPdfService {
    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float MARGIN = 44;
    private static final float CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN;

    private static final Color PURPLE = new Color(47, 31, 77);
    private static final Color PURPLE_MID = new Color(91, 68, 139);
    private static final Color PURPLE_PALE = new Color(243, 239, 250);
    private static final Color GOLD = new Color(225, 171, 53);
    private static final Color GOLD_PALE = new Color(255, 247, 225);
    private static final Color INK = new Color(37, 38, 48);
    private static final Color MUTED = new Color(102, 105, 116);
    private static final Color RULE = new Color(224, 225, 231);
    private static final Color ROW_ALT = new Color(247, 247, 250);
    private static final Color WHITE = Color.WHITE;
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR);
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("dd 'de' MMMM 'de' yyyy", PT_BR);
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM/yy", PT_BR);
    private static final int MAX_TEXT_CHARS = 600;
    private static final int CHART_MONTHS_PER_PAGE = 8;

    private final Clock clock;
    private final URI publicBaseUri;

    public ProfileActivityPdfService(Clock clock,
            @Value("${app.public-base-url:}") String publicBaseUrl) {
        this.clock = Objects.requireNonNull(clock);
        this.publicBaseUri = validatePublicBaseUrl(publicBaseUrl).orElse(null);
    }

    public byte[] generate(ProfileActivityReportDTO report, Usuario authenticatedUser) {
        if (report == null || report.statistics() == null || report.filters() == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Os dados do relatório não estão disponíveis.");
        }
        List<ProfileActivityReportDTO.Activity> activities = report.activities() == null
                ? List.of() : report.activities();
        if (activities.size() > ProfileActivityReportService.MAX_REPORT_RECORDS) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "O relatório excede o limite de atividades permitido. Refine os filtros.");
        }

        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Fonts fonts = Fonts.load(document);
            PDImageXObject logo = loadLogo(document);
            PDDocumentInformation info = document.getDocumentInformation();
            info.setTitle("Relatório de Atividades | Porto Ajuda");
            info.setAuthor("Porto Ajuda");
            info.setSubject("Histórico pessoal de voluntariado e contribuições de campanhas");
            Renderer renderer = new Renderer(document, fonts, logo, report, activities,
                    displayName(authenticatedUser), clock.instant(), publicBaseUri);
            renderer.cover();
            renderer.summary();
            renderer.charts();
            renderer.activityHistory();
            renderer.addPageNumbers();
            document.save(output);
            return output.toByteArray();
        } catch (IOException | IllegalArgumentException failure) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Não foi possível gerar o relatório PDF.");
        }
    }

    private static PDImageXObject loadLogo(PDDocument document) throws IOException {
        try (InputStream image = ProfileActivityPdfService.class.getResourceAsStream("/images/logo-night.png")) {
            if (image == null) throw new IOException("The packaged Porto Ajuda logo is unavailable.");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            image.transferTo(bytes);
            return PDImageXObject.createFromByteArray(document, bytes.toByteArray(), "porto-ajuda-logo");
        }
    }

    private static String displayName(Usuario user) {
        if (user == null) return "Pessoa usuária autenticada";
        String social = safeText(user.getNomeSocial());
        if (!social.isBlank()) return social;
        String name = safeText(user.getNome());
        return name.isBlank() ? "Pessoa usuária autenticada" : name;
    }

    private static Optional<URI> validatePublicBaseUrl(String candidate) {
        if (candidate == null || candidate.isBlank()) return Optional.empty();
        try {
            URI uri = new URI(candidate.trim()).normalize();
            String scheme = uri.getScheme();
            String host = uri.getHost();
            boolean https = "https".equalsIgnoreCase(scheme);
            boolean localDevelopment = "http".equalsIgnoreCase(scheme) && host != null
                    && (host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1"));
            if ((!https && !localDevelopment) || host == null || uri.getUserInfo() != null
                    || uri.getQuery() != null || uri.getFragment() != null
                    || (!localDevelopment && host.indexOf('.') < 1) || host.endsWith(".")
                    || (!localDevelopment && (host.equalsIgnoreCase("localhost")
                    || host.toLowerCase(Locale.ROOT).endsWith(".localhost")
                    || host.toLowerCase(Locale.ROOT).endsWith(".local")
                    || host.toLowerCase(Locale.ROOT).endsWith(".internal")
                    || host.toLowerCase(Locale.ROOT).endsWith(".test")
                    || host.toLowerCase(Locale.ROOT).endsWith(".example")))) {
                return Optional.empty();
            }
            if (!localDevelopment && looksLikeIpAddress(host)) return Optional.empty();
            String path = uri.getPath() == null ? "" : uri.getPath();
            for (String segment : path.split("/")) {
                if ("..".equals(segment) || ".".equals(segment)) return Optional.empty();
            }
            String normalized = uri.toString().replaceAll("/+$", "");
            return Optional.of(URI.create(normalized + "/"));
        } catch (URISyntaxException | IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private static boolean looksLikeIpAddress(String host) {
        if (host.indexOf(':') >= 0 || host.matches("[0-9.]+")) return true;
        return false;
    }

    private static String safeText(String value) {
        if (value == null) return "";
        String clean = Normalizer.normalize(value, Normalizer.Form.NFC)
                .replaceAll("[\\p{Cc}\\p{Cf}]", " ")
                .replaceAll("\\s+", " ").trim();
        if (clean.length() <= MAX_TEXT_CHARS) return clean;
        return clean.substring(0, MAX_TEXT_CHARS - 1).stripTrailing() + "…";
    }

    private static String formatMoney(Long cents) {
        if (cents == null) return "Indisponível";
        BigDecimal amount = BigDecimal.valueOf(cents, 2);
        NumberFormat format = NumberFormat.getCurrencyInstance(PT_BR);
        format.setRoundingMode(RoundingMode.UNNECESSARY);
        return format.format(amount);
    }

    private static String availableValue(Long value) {
        return value == null ? "Indisponível" : Long.toString(value);
    }

    private static String formatDuration(long minutes) {
        long safeMinutes = Math.max(0, minutes);
        return (safeMinutes / 60) + " h " + String.format(PT_BR, "%02d min", safeMinutes % 60);
    }

    private static String statusLabel(String status) {
        if (status == null || status.isBlank()) return "Indisponível";
        return switch (status) {
            case "PENDENTE" -> "Pendente";
            case "APROVADA" -> "Aprovada";
            case "RECUSADA", "REJEITADA" -> "Recusada";
            case "CONCLUIDA" -> "Concluída";
            case "DESISTIU" -> "Cancelada pela pessoa";
            case "CANCELADA_PELA_ONG" -> "Cancelada pela ONG";
            case "PENDING" -> "Aguardando pagamento";
            case "SUCCEEDED" -> "Confirmada";
            case "FAILED" -> "Falhou";
            case "CANCELED" -> "Cancelada";
            case "PARTIALLY_REFUNDED" -> "Estorno parcial";
            case "REFUNDED" -> "Estornada";
            case "DISPUTED" -> "Em contestação";
            case "DISPUTE_LOST" -> "Contestação perdida";
            default -> safeText(status).replace('_', ' ');
        };
    }

    private static String activityDate(ProfileActivityReportDTO.Activity activity, ZoneId zone) {
        if (activity.applicationDate() != null) return DATE.format(activity.applicationDate());
        if (activity.contributionCreatedAt() != null) {
            return DATE.format(activity.contributionCreatedAt().atZone(zone).toLocalDate());
        }
        return "Indisponível";
    }

    private static String filterDescription(ProfileActivityReportDTO.Filters filters) {
        List<String> values = new ArrayList<>();
        String type = filters.activityType();
        values.add(switch (type == null ? "tudo" : type) {
            case "voluntariado", "volunteering" -> "Voluntariado";
            case "doacao", "donations" -> "Doações";
            default -> "Todos os tipos de atividade";
        });
        if (filters.year() != null) values.add("Ano " + filters.year());
        if (filters.month() != null) values.add("Mês " + String.format(PT_BR, "%02d", filters.month()));
        if (filters.day() != null) values.add("Dia " + String.format(PT_BR, "%02d", filters.day()));
        if (filters.year() == null && filters.month() == null && filters.day() == null) values.add("Todos os períodos");
        return String.join("  ·  ", values);
    }

    private static String monthLabel(String month) {
        try {
            return MONTH_LABEL.format(YearMonth.parse(month));
        } catch (RuntimeException invalid) {
            return safeText(month);
        }
    }

    private record Fonts(PDType0Font regular, PDType0Font semibold) {
        static Fonts load(PDDocument document) throws IOException {
            try (InputStream regular = ProfileActivityPdfService.class.getResourceAsStream("/fonts/Poppins-Regular.ttf");
                    InputStream semibold = ProfileActivityPdfService.class.getResourceAsStream("/fonts/Poppins-SemiBold.ttf")) {
                if (regular == null || semibold == null) {
                    throw new IOException("Embedded report fonts are unavailable.");
                }
                return new Fonts(PDType0Font.load(document, regular, true),
                        PDType0Font.load(document, semibold, true));
            }
        }
    }

    private static final class Renderer {
        private static final float FOOTER_Y = 29;
        private final PDDocument document;
        private final Fonts fonts;
        private final PDImageXObject logo;
        private final ProfileActivityReportDTO report;
        private final List<ProfileActivityReportDTO.Activity> activities;
        private final String userName;
        private final Instant generatedAt;
        private final URI publicBaseUri;
        private Page page;

        private Renderer(PDDocument document, Fonts fonts, PDImageXObject logo, ProfileActivityReportDTO report,
                List<ProfileActivityReportDTO.Activity> activities, String userName, Instant generatedAt,
                URI publicBaseUri) {
            this.document = document;
            this.fonts = fonts;
            this.logo = logo;
            this.report = report;
            this.activities = activities;
            this.userName = userName;
            this.generatedAt = generatedAt;
            this.publicBaseUri = publicBaseUri;
        }

        private void cover() throws IOException {
            PDPage cover = new PDPage(PDRectangle.A4);
            document.addPage(cover);
            try (PDPageContentStream stream = new PDPageContentStream(document, cover)) {
                fill(stream, 0, 0, PAGE_WIDTH, PAGE_HEIGHT, WHITE);
                fill(stream, 0, 526, PAGE_WIDTH, 316, PURPLE);
                fill(stream, 0, 519, PAGE_WIDTH, 7, GOLD);
                circle(stream, PAGE_WIDTH - 54, 728, 122, new Color(87, 65, 126));
                circle(stream, PAGE_WIDTH - 54, 728, 88, PURPLE);
                drawBrandMark(stream, 48, 736, 66);
                text(stream, fonts.semibold(), 12, WHITE, 126, 771, "PORTO AJUDA");
                text(stream, fonts.regular(), 8, new Color(226, 218, 238), 126, 756,
                        "Cuidado que conecta pessoas e causas");
                text(stream, fonts.semibold(), 9, GOLD, 48, 683, "RELATÓRIO PESSOAL");
                text(stream, fonts.semibold(), 32, WHITE, 48, 637, "Relatório de");
                text(stream, fonts.semibold(), 32, WHITE, 48, 599, "Atividades");
                fill(stream, 48, 574, 74, 3, GOLD);
                text(stream, fonts.regular(), 10, new Color(234, 229, 242), 48, 552,
                        "Seu histórico de participação e impacto na comunidade");

                text(stream, fonts.semibold(), 8, MUTED, 48, 472, "PESSOA USUÁRIA");
                wrappedText(stream, fonts.semibold(), 18, INK, 48, 444, safeText(userName), CONTENT_WIDTH, 21, 2);
                text(stream, fonts.regular(), 9, MUTED, 48, 424,
                        "Gerado em " + LONG_DATE.format(generatedAt.atZone(zone())));

                fill(stream, 48, 328, CONTENT_WIDTH, 69, PURPLE_PALE);
                fill(stream, 48, 328, 3, 69, GOLD);
                text(stream, fonts.semibold(), 8, PURPLE, 63, 375, "FILTROS APLICADOS");
                wrappedText(stream, fonts.regular(), 9, INK, 63, 356,
                        filterDescription(report.filters()), CONTENT_WIDTH - 30, 13, 2);

                drawCoverMetric(stream, 48, 240, "ATIVIDADES", Long.toString(report.statistics().activitiesCount()));
                drawCoverMetric(stream, 235, 240, "CONCLUÍDAS", Long.toString(report.statistics().completedApplications()));
                drawCoverMetric(stream, 422, 240, "TEMPO REGISTRADO", formatDuration(report.statistics().completedVolunteerDurationMinutes()));

                boolean financial = donationApplicable();
                if (financial) {
                    fill(stream, 48, 112, CONTENT_WIDTH, 83, GOLD_PALE);
                    text(stream, fonts.semibold(), 8, PURPLE, 63, 175, "DOAÇÕES DIRETAS");
                    wrappedText(stream, fonts.regular(), 8.5f, INK, 63, 157,
                            "Ainda não conciliadas com contas de usuário. O subtotal confirmado de vaquinhas não representa o total completo entre canais.",
                            CONTENT_WIDTH - 30, 12, 3);
                    text(stream, fonts.semibold(), 8, PURPLE, 63, 124,
                            "TOTAL GERAL ENTRE CANAIS: INDISPONÍVEL");
                } else {
                    fill(stream, 48, 125, CONTENT_WIDTH, 60, ROW_ALT);
                    text(stream, fonts.semibold(), 8, MUTED, 63, 162, "INDICADORES FINANCEIROS");
                    wrappedText(stream, fonts.regular(), 8.5f, INK, 63, 143,
                            "Não se aplicam ao filtro de voluntariado.", CONTENT_WIDTH - 30, 12, 2);
                }
                text(stream, fonts.regular(), 7.5f, MUTED, 48, 63,
                        "Documento pessoal gerado a partir do histórico autenticado da sua conta Porto Ajuda.");
            }
        }

        private void summary() throws IOException {
            startPage("Visão geral", "Indicadores calculados para os filtros selecionados");
            long applicationCount = report.statistics().applicationsByStatus() == null ? 0
                    : report.statistics().applicationsByStatus().values().stream().filter(Objects::nonNull)
                            .mapToLong(Long::longValue).sum();
            String duration = (report.statistics().volunteerDurationComplete() ? "" : "Parcial ")
                    + formatDuration(report.statistics().completedVolunteerDurationMinutes());
            boolean financial = donationApplicable();
            ProfileActivityReportDTO.DonationStatistics donation = report.statistics().donations();
            String donationCount = financial ? availableValue(donation == null ? null : donation.confirmedCampaignDonations()) : "Não aplicável";
            String campaignGross = financial ? formatMoney(donation == null ? null : donation.confirmedGrossAmountCents()) : "Não aplicável";
            List<Metric> metrics = List.of(
                    new Metric("Atividades", Long.toString(report.statistics().activitiesCount()), "No conjunto filtrado"),
                    new Metric("Candidaturas", Long.toString(applicationCount), "Todos os status"),
                    new Metric("Concluídas", Long.toString(report.statistics().completedApplications()), "Voluntariado concluído"),
                    new Metric("Tempo voluntário", duration, report.statistics().volunteerDurationComplete()
                            ? "Horas registradas" : "Há conclusões sem duração informada"),
                    new Metric("Vaquinhas confirmadas", donationCount, "Pagamentos confirmados pela Stripe"),
                    new Metric("Subtotal bruto em vaquinhas", campaignGross, "Valor do doador, após ajustes do ledger"));
            sectionHeader("Resumo do período", "A contagem de atividades considera todos os registros retornados pelo histórico.",
                    metricGridHeight(metrics));
            drawMetricGrid(metrics);

            if (financial) {
                String net = formatMoney(donation == null ? null : donation.confirmedNgoNetAmountCents());
                boolean campaignAvailable = report.completeness() != null
                        && "AVAILABLE".equals(report.completeness().campaignDonationHistory());
                boolean hasConfirmedCampaignAmounts = donation != null
                        && donation.confirmedCampaignDonations() != null
                        && donation.confirmedCampaignDonations() > 0;
                sectionHeader("Contexto financeiro", "Subtotais de campanhas não equivalem ao total de todas as doações.",
                        65);
                drawCallout("Total de doações entre canais: INDISPONÍVEL",
                        campaignAvailable
                                ? (hasConfirmedCampaignAmounts
                                        ? "Doações diretas não são vinculadas a contas. Subtotal bruto confirmado em vaquinhas: "
                                                + campaignGross + ". Recebido líquido pelas ONGs: " + net + "."
                                        : "Nenhuma doação de campanha foi confirmada nos filtros selecionados. Doações diretas não são vinculadas a contas. Recebido líquido pelas ONGs: " + net + ".")
                                : "O histórico de vaquinhas também está indisponível. Doações diretas não são conciliadas com contas.",
                        GOLD_PALE, PURPLE);
            } else {
                sectionHeader("Indicadores financeiros", "Não aplicáveis ao filtro de voluntariado.", 52);
                drawCallout("Doações: não aplicável", "O filtro selecionado exclui atividades de doação.",
                        ROW_ALT, MUTED);
            }
            if (report.completeness() != null && !report.completeness().activitiesComplete()) {
                drawCallout("Completude dos dados", safeText(report.completeness().note()),
                        new Color(255, 244, 230), new Color(140, 92, 30));
            }
        }

        private void charts() throws IOException {
            boolean hasVolunteerRecords = volunteeringCount() > 0;
            ProfileActivityReportDTO.DonationStatistics donations = report.statistics().donations();
            boolean hasDonationRecords = donationApplicable() && donations != null
                    && donations.confirmedCampaignDonations() != null
                    && donations.confirmedCampaignDonations() > 0;
            startPage("Gráficos", "Visualizações vetoriais dos dados filtrados");
            sectionHeader("Status das candidaturas", "Distribuição das candidaturas de voluntariado no período.",
                    statusChartSpace(hasVolunteerRecords));
            drawStatusChart(hasVolunteerRecords);
            drawMonthlyVolunteeringCharts(hasVolunteerRecords);
            if (hasDonationRecords) {
                drawMonthlyCampaignCharts();
                drawNgoChart();
            }
        }

        private float statusChartSpace(boolean hasVolunteerRecords) {
            if (!hasVolunteerRecords) return 65;
            Map<String, Long> counts = report.statistics().applicationsByStatus();
            long rows = counts == null ? 0 : counts.values().stream().filter(Objects::nonNull)
                    .filter(value -> value > 0).count();
            return rows == 0 ? 65 : 58 + rows * 23;
        }

        private void activityHistory() throws IOException {
            startPage("Histórico detalhado", "Atividades em ordem cronológica decrescente");
            sectionHeader("Registro de atividades", "Os valores de doação aparecem apenas para pagamentos confirmados.",
                    activities.isEmpty() ? 62 : 54);
            if (activities.isEmpty()) {
                drawNoData("Nenhuma atividade corresponde aos filtros selecionados.");
                return;
            }
            List<List<String>> firstWrapped = wrapCells(activityCells(activities.get(0)));
            float firstRowHeight = tableRowHeight(firstWrapped);
            drawActivityTableHeader(firstRowHeight);
            boolean alternate = false;
            for (ProfileActivityReportDTO.Activity activity : activities) {
                List<String> cells = activityCells(activity);
                List<List<String>> wrapped = wrapCells(cells);
                float rowHeight = tableRowHeight(wrapped);
                if (page.y - rowHeight < 55) {
                    startPage("Histórico detalhado", "Continuação do registro cronológico");
                    drawActivityTableHeader(rowHeight);
                }
                drawActivityRow(activity, wrapped, rowHeight, alternate);
                page.y -= rowHeight;
                alternate = !alternate;
            }
            if (hasCertificate()) {
                String information;
                if (publicBaseUri != null) {
                    information = "Os links abrem a rota autenticada permanente. Uma sessão válida é necessária; a cada acesso autorizado, o servidor obtém uma nova URL temporária do armazenamento privado.";
                    List<String> lines = wrap(information, fonts.regular(), 8, CONTENT_WIDTH - 12);
                    sectionHeader("Acesso aos certificados", "Os links exigem uma sessão válida no navegador.",
                            lines.size() * 11 + 5);
                    drawParagraph(information, 8, MUTED, 11);
                } else {
                    information = "Os certificados disponíveis podem ser acessados em Perfil > Registro após iniciar sessão.";
                    List<String> lines = wrap(information, fonts.regular(), 8, CONTENT_WIDTH - 12);
                    sectionHeader("Certificados", "A URL pública do aplicativo não está configurada para links externos.",
                            lines.size() * 11 + 5);
                    drawParagraph(information, 8, MUTED, 11);
                }
            }
        }

        private void drawMetricGrid(List<Metric> metrics) throws IOException {
            float gap = 10;
            float cardWidth = (CONTENT_WIDTH - gap * 2) / 3;
            for (int row = 0; row * 3 < metrics.size(); row++) {
                int start = row * 3;
                int end = Math.min(metrics.size(), start + 3);
                List<MetricLayout> layouts = new ArrayList<>();
                float rowHeight = 70;
                for (int i = start; i < end; i++) {
                    MetricLayout layout = layoutMetric(metrics.get(i), cardWidth);
                    layouts.add(layout);
                    rowHeight = Math.max(rowHeight, layout.height());
                }
                float rowTop = page.y;
                for (int i = start; i < end; i++) {
                    int col = i - start;
                    float x = MARGIN + col * (cardWidth + gap);
                    drawMetricCard(x, rowTop, cardWidth, rowHeight, metrics.get(i), layouts.get(col));
                }
                page.y -= rowHeight + gap;
            }
        }

        private float metricGridHeight(List<Metric> metrics) throws IOException {
            float cardWidth = (CONTENT_WIDTH - 20) / 3;
            float height = 0;
            for (int start = 0; start < metrics.size(); start += 3) {
                float rowHeight = 70;
                for (int i = start; i < Math.min(metrics.size(), start + 3); i++) {
                    rowHeight = Math.max(rowHeight, layoutMetric(metrics.get(i), cardWidth).height());
                }
                height += rowHeight + 10;
            }
            return height;
        }

        private MetricLayout layoutMetric(Metric metric, float width) throws IOException {
            float textWidth = width - 24;
            List<String> label = wrap(metric.label(), fonts.semibold(), 7, textWidth);
            String value = safeText(metric.value());
            float valueSize = value.length() > 28 ? 11 : value.length() > 20 ? 12 : value.length() > 14 ? 14 : 17;
            List<String> valueLines = wrap(value, fonts.semibold(), valueSize, textWidth);
            List<String> caption = wrap(metric.caption(), fonts.regular(), 6.6f, textWidth);
            float height = 12 + label.size() * 8.6f + 10 + valueLines.size() * (valueSize + 1)
                    + 4 + caption.size() * 8 + 9;
            return new MetricLayout(label, valueLines, caption, valueSize, Math.max(70, height));
        }

        private void drawMetricCard(float x, float top, float width, float height,
                Metric metric, MetricLayout layout) throws IOException {
            float y = top - height;
            fill(page.stream, x, y, width, height, WHITE);
            stroke(page.stream, x, y, width, height, RULE, 0.8f);
            fill(page.stream, x, y, 3, height, GOLD);
            float textY = top - 15;
            for (String line : layout.labelLines()) {
                text(page.stream, fonts.semibold(), 7, MUTED, x + 12, textY, line);
                textY -= 8.6f;
            }
            textY -= 10;
            for (String line : layout.valueLines()) {
                text(page.stream, fonts.semibold(), layout.valueSize(), PURPLE, x + 12, textY, line);
                textY -= layout.valueSize() + 1;
            }
            textY -= 2;
            for (String line : layout.captionLines()) {
                text(page.stream, fonts.regular(), 6.6f, MUTED, x + 12, textY, line);
                textY -= 8;
            }
        }

        private void drawStatusChart(boolean hasVolunteerRecords) throws IOException {
            Map<String, Long> counts = report.statistics().applicationsByStatus();
            List<Map.Entry<String, Long>> nonZero = counts == null ? List.of() : counts.entrySet().stream()
                    .filter(entry -> entry.getValue() != null && entry.getValue() > 0)
                    .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).toList();
            if (!hasVolunteerRecords || nonZero.isEmpty()) {
                drawNoData("Não há candidaturas de voluntariado para exibir.");
                return;
            }
            float height = 44 + nonZero.size() * 23;
            ensure(height, "Status das candidaturas");
            chartPanel(MARGIN, page.y - height, CONTENT_WIDTH, height);
            float panelRight = MARGIN + CONTENT_WIDTH;
            float barX = MARGIN + 143;
            float valueRight = panelRight - 14;
            float labelGap = 8;
            float widestValueLabel = 0;
            for (var entry : nonZero) {
                float labelWidth = fonts.semibold().getStringWidth(Long.toString(entry.getValue())) * 8f / 1000f;
                widestValueLabel = Math.max(widestValueLabel, labelWidth);
            }
            float maxWidth = Math.max(3, valueRight - labelGap - widestValueLabel - barX);
            long max = nonZero.stream().mapToLong(Map.Entry::getValue).max().orElse(1);
            float y = page.y - 28;
            for (var entry : nonZero) {
                text(page.stream, fonts.regular(), 8, INK, MARGIN + 14, y, statusLabel(entry.getKey()));
                float barWidth = scale(entry.getValue(), max, maxWidth);
                fill(page.stream, barX, y - 3, maxWidth, 10, ROW_ALT);
                fill(page.stream, barX, y - 3, Math.min(maxWidth, Math.max(3, barWidth)), 10, PURPLE_MID);
                rightText(page.stream, fonts.semibold(), 8, PURPLE, valueRight, y,
                        Long.toString(entry.getValue()));
                y -= 23;
            }
            page.y -= height + 14;
        }

        private void drawMonthlyVolunteeringCharts(boolean hasVolunteerRecords) throws IOException {
            List<ProfileActivityReportDTO.MonthlyVolunteering> values = report.statistics().monthlyVolunteering() == null
                    ? List.of() : report.statistics().monthlyVolunteering();
            if (!hasVolunteerRecords || values.isEmpty()) {
                sectionHeader("Atividade mensal de voluntariado", "Candidaturas agrupadas pela data de candidatura.", 65);
                drawNoData("Não há atividade mensal de voluntariado para exibir.");
                sectionHeader("Horas concluídas por mês", "Duração registrada para atividades concluídas.", 65);
                drawNoData("Não há horas concluídas no conjunto filtrado.");
                return;
            }
            for (int from = 0; from < values.size(); from += CHART_MONTHS_PER_PAGE) {
                List<ProfileActivityReportDTO.MonthlyVolunteering> chunk = values.subList(from,
                        Math.min(values.size(), from + CHART_MONTHS_PER_PAGE));
                sectionHeader(from == 0 ? "Atividade mensal de voluntariado" : "Atividade mensal de voluntariado · continuação",
                        "Candidaturas agrupadas pela data de candidatura.", 165);
                drawMonthlyPanel("Candidaturas por mês", chunk,
                        ProfileActivityReportDTO.MonthlyVolunteering::applications, PURPLE_MID);
                sectionHeader(from == 0 ? "Horas concluídas por mês" : "Horas concluídas por mês · continuação",
                        "Duração registrada para atividades concluídas.", 165);
                drawMonthlyPanel("Horas concluídas", chunk,
                        ProfileActivityReportDTO.MonthlyVolunteering::completedDurationMinutes, GOLD);
            }
        }

        private void drawMonthlyCampaignCharts() throws IOException {
            List<ProfileActivityReportDTO.MonthlyCampaignDonations> values = report.statistics().monthlyCampaignDonations() == null
                    ? List.of() : report.statistics().monthlyCampaignDonations();
            boolean meaningful = values.stream().anyMatch(value -> value.grossAmountCents() > 0);
            if (!meaningful) return;
            for (int from = 0; from < values.size(); from += CHART_MONTHS_PER_PAGE) {
                List<ProfileActivityReportDTO.MonthlyCampaignDonations> chunk = values.subList(from,
                        Math.min(values.size(), from + CHART_MONTHS_PER_PAGE));
                sectionHeader(from == 0 ? "Doações confirmadas por mês" : "Doações confirmadas por mês · continuação",
                        "Valor bruto efetivamente confirmado, ajustado pelo ledger Stripe.", 170);
                drawMoneyMonthlyPanel(chunk);
            }
        }

        private void drawNgoChart() throws IOException {
            List<ProfileActivityReportDTO.CampaignDonationsByNgo> values = report.statistics().campaignDonationsByNgo() == null
                    ? List.of() : report.statistics().campaignDonationsByNgo().stream()
                            .sorted(Comparator.comparingLong(ProfileActivityReportDTO.CampaignDonationsByNgo::grossAmountCents).reversed())
                            .toList();
            List<ProfileActivityReportDTO.CampaignDonationsByNgo> meaningful = values.stream()
                    .filter(value -> value.grossAmountCents() > 0).toList();
            if (meaningful.isEmpty()) return;
            int from = 0;
            while (from < meaningful.size()) {
                List<ProfileActivityReportDTO.CampaignDonationsByNgo> chunk = new ArrayList<>();
                List<List<String>> labels = new ArrayList<>();
                float height = 38;
                while (from + chunk.size() < meaningful.size()) {
                    var candidate = meaningful.get(from + chunk.size());
                    List<String> candidateLabel = wrap(safeText(candidate.ngoName()), fonts.regular(), 7.2f, 112);
                    float candidateHeight = Math.max(22, candidateLabel.size() * 8.3f + 10);
                    if (!chunk.isEmpty() && height + candidateHeight > 470) break;
                    chunk.add(candidate);
                    labels.add(candidateLabel);
                    height += candidateHeight;
                }
                sectionHeader(from == 0 ? "Distribuição por ONG" : "Distribuição por ONG · continuação",
                        "Valores brutos confirmados atribuídos a cada organização.", height + 12);
                chartPanel(MARGIN, page.y - height, CONTENT_WIDTH, height);
                long max = chunk.stream().mapToLong(ProfileActivityReportDTO.CampaignDonationsByNgo::grossAmountCents).max().orElse(1);
                float maxBar = CONTENT_WIDTH - 225;
                float rowTop = page.y - 14;
                for (int i = 0; i < chunk.size(); i++) {
                    var ngo = chunk.get(i);
                    float rowHeight = Math.max(22, labels.get(i).size() * 8.3f + 10);
                    float labelY = rowTop - 8;
                    for (String label : labels.get(i)) {
                        text(page.stream, fonts.regular(), 7.2f, INK, MARGIN + 13, labelY, label);
                        labelY -= 8.3f;
                    }
                    float bar = scale(ngo.grossAmountCents(), max, maxBar);
                    float barY = rowTop - rowHeight / 2 - 4;
                    fill(page.stream, MARGIN + 145, barY, maxBar, 8, ROW_ALT);
                    fill(page.stream, MARGIN + 145, barY, Math.max(3, bar), 8, PURPLE_MID);
                    rightText(page.stream, fonts.semibold(), 6.3f, PURPLE, PAGE_WIDTH - MARGIN - 8, rowTop - 9,
                            formatMoney(ngo.grossAmountCents()));
                    line(page.stream, MARGIN + 10, rowTop - rowHeight, PAGE_WIDTH - MARGIN - 10,
                            rowTop - rowHeight, RULE, 0.35f);
                    rowTop -= rowHeight;
                }
                page.y -= height + 12;
                from += chunk.size();
            }
        }

        private void drawMonthlyPanel(String title,
                List<ProfileActivityReportDTO.MonthlyVolunteering> values,
                ToLongFunction<ProfileActivityReportDTO.MonthlyVolunteering> metric, Color barColor) throws IOException {
            float x = MARGIN;
            float width = CONTENT_WIDTH;
            float height = 154;
            chartPanel(x, page.y - height, width, height);
            text(page.stream, fonts.semibold(), 8.5f, PURPLE, x + 13, page.y - 20, title);
            long max = Math.max(1, values.stream().mapToLong(metric).max().orElse(0));
            float plotX = x + 24;
            float plotY = page.y - 113;
            float plotWidth = width - 44;
            float plotHeight = 72;
            drawGrid(page.stream, plotX, plotY, plotWidth, plotHeight);
            float step = plotWidth / values.size();
            float barWidth = Math.max(3, Math.min(16, step * 0.58f));
            for (int i = 0; i < values.size(); i++) {
                var item = values.get(i);
                long value = metric.applyAsLong(item);
                float barHeight = scale(value, max, plotHeight);
                float bx = plotX + i * step + (step - barWidth) / 2;
                fill(page.stream, bx, plotY, barWidth, Math.max(1, barHeight), barColor);
                String label = monthLabel(item.month());
                centerText(page.stream, fonts.regular(), 5.4f, MUTED, bx + barWidth / 2, plotY - 11, label);
                if (value > 0) centerText(page.stream, fonts.semibold(), 5.5f, INK, bx + barWidth / 2,
                        plotY + barHeight + 3, formatChartValue(value, title));
            }
            page.y -= height + 11;
        }

        private void drawMoneyMonthlyPanel(List<ProfileActivityReportDTO.MonthlyCampaignDonations> values) throws IOException {
            float height = 158;
            chartPanel(MARGIN, page.y - height, CONTENT_WIDTH, height);
            text(page.stream, fonts.semibold(), 8.5f, PURPLE, MARGIN + 13, page.y - 20,
                    "Subtotal bruto de campanhas confirmado");
            long max = Math.max(1, values.stream().mapToLong(ProfileActivityReportDTO.MonthlyCampaignDonations::grossAmountCents).max().orElse(0));
            float plotX = MARGIN + 29;
            float plotY = page.y - 116;
            float plotWidth = CONTENT_WIDTH - 48;
            float plotHeight = 73;
            drawGrid(page.stream, plotX, plotY, plotWidth, plotHeight);
            float step = plotWidth / values.size();
            float barWidth = Math.max(3, Math.min(18, step * 0.6f));
            for (int i = 0; i < values.size(); i++) {
                var item = values.get(i);
                float barHeight = scale(item.grossAmountCents(), max, plotHeight);
                float bx = plotX + i * step + (step - barWidth) / 2;
                fill(page.stream, bx, plotY, barWidth, Math.max(1, barHeight), GOLD);
                centerText(page.stream, fonts.regular(), 5.5f, MUTED, bx + barWidth / 2,
                        plotY - 11, monthLabel(item.month()));
                if (item.grossAmountCents() > 0) centerText(page.stream, fonts.semibold(), 5.2f, INK,
                        bx + barWidth / 2, plotY + barHeight + 3, compactMoney(item.grossAmountCents()));
            }
            page.y -= height + 12;
        }

        private void drawGrid(PDPageContentStream stream, float x, float y, float width, float height) throws IOException {
            for (int i = 0; i <= 3; i++) {
                float gy = y + i * height / 3;
                line(stream, x, gy, x + width, gy, RULE, 0.55f);
            }
        }

        private List<String> activityCells(ProfileActivityReportDTO.Activity activity) {
            String name = safeText(activity.opportunity());
            if (name.isBlank()) name = "Contribuição em campanha";
            String ngo = safeText(activity.ngoName());
            if (ngo.isBlank()) ngo = "ONG não informada";
            String type = "voluntariado".equals(activity.type()) ? "Voluntariado" : "Doação";
            String date = activityDate(activity, zone());
            String status = statusLabel(activity.status());
            String detail = "voluntariado".equals(activity.type())
                    ? activity.volunteerDurationMinutes() == null ? "—" : formatDuration(activity.volunteerDurationMinutes())
                            + (activity.completionDate() == null ? "" : "  ·  Concluída " + DATE.format(activity.completionDate()))
                    : Boolean.TRUE.equals(activity.paymentConfirmed())
                            ? formatMoney(activity.donorGrossAmountCents()) : "Não confirmada";
            String certificate = Boolean.TRUE.equals(activity.certificateAvailable())
                    ? publicBaseUri == null ? "Disponível no perfil" : "Abrir certificado" : "—";
            return List.of(name, ngo, type, date, status, detail, certificate);
        }

        private List<List<String>> wrapCells(List<String> cells) throws IOException {
            float[] widths = tableWidths();
            List<List<String>> result = new ArrayList<>(cells.size());
            for (int i = 0; i < cells.size(); i++) {
                float fontSize = i == 6 ? 6.0f : i == 2 ? 6.1f : 6.4f;
                result.add(wrap(cells.get(i), fonts.regular(), fontSize, widths[i] - 8));
            }
            return result;
        }

        private float tableRowHeight(List<List<String>> cells) {
            int lines = cells.stream().mapToInt(List::size).max().orElse(1);
            return Math.max(30, lines * 8.6f + 14);
        }

        private void drawActivityTableHeader(float minimumRowHeight) throws IOException {
            float[] widths = tableWidths();
            float height = 24;
            if (page.y - height - minimumRowHeight < 55) {
                startPage("Histórico detalhado", "Continuação do registro cronológico");
            }
            float x = MARGIN;
            float y = page.y - height;
            fill(page.stream, MARGIN, y, CONTENT_WIDTH, height, PURPLE);
            String[] titles = {"Atividade", "ONG", "Tipo", "Data", "Status", "Detalhe", "Cert."};
            for (int i = 0; i < titles.length; i++) {
                text(page.stream, fonts.semibold(), 6.5f, WHITE, x + 4, y + 8, titles[i]);
                x += widths[i];
            }
            page.y = y;
        }

        private void drawActivityRow(ProfileActivityReportDTO.Activity activity, List<List<String>> cells,
                float rowHeight, boolean alternate) throws IOException {
            float[] widths = tableWidths();
            float rowBottom = page.y - rowHeight;
            fill(page.stream, MARGIN, rowBottom, CONTENT_WIDTH, rowHeight, alternate ? ROW_ALT : WHITE);
            float x = MARGIN;
            for (int i = 0; i < cells.size(); i++) {
                float fontSize = i == 6 ? 6.0f : i == 2 ? 6.1f : 6.4f;
                float textY = page.y - 11;
                for (String line : cells.get(i)) {
                    text(page.stream, i == 6 && publicBaseUri != null && Boolean.TRUE.equals(activity.certificateAvailable())
                                    ? fonts.semibold() : fonts.regular(),
                            fontSize,
                            i == 6 && publicBaseUri != null && Boolean.TRUE.equals(activity.certificateAvailable())
                                    ? PURPLE_MID : INK,
                            x + 4, textY, line);
                    textY -= 8.6f;
                }
                if (i == 6 && publicBaseUri != null && Boolean.TRUE.equals(activity.certificateAvailable())) {
                    addCertificateAnnotation(page.page, activity, x + 2, rowBottom + 2, widths[i] - 4, rowHeight - 4);
                }
                x += widths[i];
            }
            line(page.stream, MARGIN, rowBottom, MARGIN + CONTENT_WIDTH, rowBottom, RULE, 0.45f);
        }

        private void addCertificateAnnotation(PDPage targetPage, ProfileActivityReportDTO.Activity activity,
                float x, float y, float width, float height) throws IOException {
            if (activity.applicationId() == null || !Boolean.TRUE.equals(activity.certificateAvailable())) return;
            if (activity.applicationId() < 1 || activity.applicationId() > Integer.MAX_VALUE) return;
            String stablePath = "/pages/certificado.html?candidaturaId=" + activity.applicationId();
            if (activity.certificateEndpoint() != null && !stablePath.equals(activity.certificateEndpoint())) return;
            URI target = publicBaseUri.resolve(stablePath.substring(1));
            boolean localDevelopment = "http".equalsIgnoreCase(target.getScheme())
                    && (target.getHost().equalsIgnoreCase("localhost") || target.getHost().equals("127.0.0.1"));
            if ((!"https".equalsIgnoreCase(target.getScheme()) && !localDevelopment)
                    || !Objects.equals(publicBaseUri.getHost(), target.getHost())) return;
            PDAnnotationLink link = new PDAnnotationLink();
            link.setRectangle(new PDRectangle(x, y, width, height));
            PDBorderStyleDictionary border = new PDBorderStyleDictionary();
            border.setWidth(0);
            link.setBorderStyle(border);
            PDActionURI action = new PDActionURI();
            action.setURI(target.toASCIIString());
            link.setAction(action);
            targetPage.getAnnotations().add(link);
        }

        private void startPage(String title, String subtitle) throws IOException {
            if (page != null) page.stream.close();
            PDPage targetPage = new PDPage(PDRectangle.A4);
            document.addPage(targetPage);
            PDPageContentStream stream = new PDPageContentStream(document, targetPage);
            fill(stream, 0, 0, PAGE_WIDTH, PAGE_HEIGHT, WHITE);
            fill(stream, 0, PAGE_HEIGHT - 72, PAGE_WIDTH, 72, PURPLE);
            fill(stream, 0, PAGE_HEIGHT - 76, PAGE_WIDTH, 4, GOLD);
            text(stream, fonts.semibold(), 7.5f, GOLD, MARGIN, PAGE_HEIGHT - 25, "PORTO AJUDA");
            wrappedText(stream, fonts.semibold(), 15, WHITE, MARGIN, PAGE_HEIGHT - 48,
                    title, CONTENT_WIDTH, 17, 1);
            wrappedText(stream, fonts.regular(), 7.5f, new Color(231, 226, 239), MARGIN,
                    PAGE_HEIGHT - 64, subtitle, CONTENT_WIDTH, 9, 1);
            page = new Page(targetPage, stream, PAGE_HEIGHT - 101);
        }

        private void sectionHeader(String title, String subtitle, float minimumContentHeight) throws IOException {
            float textWidth = CONTENT_WIDTH - 16;
            List<String> titleLines = wrap(title, fonts.semibold(), 11, textWidth);
            List<String> subtitleLines = subtitle == null || subtitle.isBlank() ? List.of()
                    : wrap(subtitle, fonts.regular(), 7.2f, textWidth);
            float height = 20 + titleLines.size() * 12 + subtitleLines.size() * 9;
            ensure(height + minimumContentHeight, title);
            fill(page.stream, MARGIN, page.y - 8 - Math.min(28, height - 8), 3,
                    Math.min(28, height - 8), GOLD);
            float titleY = page.y - 16;
            for (String line : titleLines) {
                text(page.stream, fonts.semibold(), 11, PURPLE, MARGIN + 11, titleY, line);
                titleY -= 12;
            }
            float subtitleY = titleY - 3;
            for (String line : subtitleLines) {
                text(page.stream, fonts.regular(), 7.2f, MUTED, MARGIN + 11, subtitleY, line);
                subtitleY -= 9;
            }
            page.y -= height;
        }

        private void ensure(float requiredHeight, String continuationTitle) throws IOException {
            float maximumContent = PAGE_HEIGHT - 101 - 55;
            if (!Float.isFinite(requiredHeight) || requiredHeight > maximumContent) {
                throw new IOException("A PDF report section exceeds the available page height.");
            }
            if (page.y - requiredHeight < 55) {
                startPage(continuationTitle, "Continuação do relatório");
            }
        }

        private void drawNoData(String message) throws IOException {
            float height = 53;
            ensure(height + 12, "Relatório de Atividades");
            fill(page.stream, MARGIN, page.y - height, CONTENT_WIDTH, height, ROW_ALT);
            text(page.stream, fonts.semibold(), 8, MUTED, MARGIN + 15, page.y - 22, "Sem dados para exibir");
            wrappedText(page.stream, fonts.regular(), 7.4f, MUTED, MARGIN + 15, page.y - 37,
                    message, CONTENT_WIDTH - 30, 9, 2);
            page.y -= height + 12;
        }

        private void drawCallout(String title, String body, Color background, Color accent) throws IOException {
            List<String> lines = wrap(body, fonts.regular(), 7.5f, CONTENT_WIDTH - 36);
            float maxLines = Math.max(1, (page.y - 55 - 38) / 10);
            int linesPerCard = Math.max(1, (int) maxLines);
            int from = 0;
            boolean first = true;
            do {
                List<String> chunk = lines.subList(from, Math.min(lines.size(), from + linesPerCard));
                float height = Math.max(52, 30 + chunk.size() * 10);
                ensure(height + 8, "Contexto financeiro · continuação");
                drawCalloutCard(first ? title : title + " · continuação", chunk, height, background, accent);
                from += chunk.size();
                first = false;
            } while (from < lines.size());
        }

        private void drawCalloutCard(String title, List<String> lines, float height, Color background, Color accent)
                throws IOException {
            fill(page.stream, MARGIN, page.y - height, CONTENT_WIDTH, height, background);
            fill(page.stream, MARGIN, page.y - height, 3, height, accent);
            text(page.stream, fonts.semibold(), 8, accent, MARGIN + 13, page.y - 17, safeText(title));
            float y = page.y - 32;
            for (String line : lines) {
                text(page.stream, fonts.regular(), 7.5f, INK, MARGIN + 13, y, line);
                y -= 10;
            }
            page.y -= height + 13;
        }

        private void drawParagraph(String value, float size, Color color, float lineHeight) throws IOException {
            List<String> lines = wrap(value, fonts.regular(), size, CONTENT_WIDTH - 12);
            float blockHeight = lines.size() * lineHeight + 5;
            ensure(blockHeight, "Continuação");
            float y = page.y - size - 2;
            for (String line : lines) {
                text(page.stream, fonts.regular(), size, color, MARGIN + 6, y, line);
                y -= lineHeight;
            }
            page.y -= blockHeight;
        }

        private void chartPanel(float x, float y, float width, float height) throws IOException {
            fill(page.stream, x, y, width, height, WHITE);
            stroke(page.stream, x, y, width, height, RULE, 0.65f);
        }

        private void drawCoverMetric(PDPageContentStream stream, float x, float y, String label, String value) throws IOException {
            text(stream, fonts.semibold(), 7, MUTED, x, y, label);
            wrappedText(stream, fonts.semibold(), 14, PURPLE, x, y - 22, safeText(value), 138, 17, 2);
        }

        private void drawBrandMark(PDPageContentStream stream, float x, float y, float diameter) throws IOException {
            float aspect = (float) logo.getHeight() / logo.getWidth();
            float width = diameter;
            float height = diameter * aspect;
            stream.drawImage(logo, x, y + (diameter - height) / 2, width, height);
        }

        private void addPageNumbers() throws IOException {
            if (page != null) {
                page.stream.close();
                page = null;
            }
            int total = document.getNumberOfPages();
            for (int i = 0; i < total; i++) {
                PDPage target = document.getPage(i);
                try (PDPageContentStream footer = new PDPageContentStream(document, target,
                        PDPageContentStream.AppendMode.APPEND, true, true)) {
                    line(footer, MARGIN, 47, PAGE_WIDTH - MARGIN, 47, RULE, 0.65f);
                    text(footer, fonts.regular(), 7, MUTED, MARGIN, FOOTER_Y,
                            "Porto Ajuda  ·  Relatório de Atividades");
                    rightText(footer, fonts.semibold(), 7, PURPLE, PAGE_WIDTH - MARGIN, FOOTER_Y,
                            "Página " + (i + 1) + " de " + total);
                }
            }
        }

        private String[] activityTableHeaders() {
            return new String[]{"Atividade", "ONG", "Tipo", "Data", "Status", "Detalhe", "Cert."};
        }

        private float[] tableWidths() {
            return new float[]{125, 86, 60, 56, 65, 73, 42};
        }

        private boolean donationApplicable() {
            ProfileActivityReportDTO.DonationStatistics donation = report.statistics().donations();
            return donation != null && "APPLICABLE".equals(donation.applicability());
        }

        private boolean hasCertificate() {
            return activities.stream().anyMatch(activity -> Boolean.TRUE.equals(activity.certificateAvailable()));
        }

        private long volunteeringCount() {
            return report.statistics().applicationsByStatus() == null ? 0
                    : report.statistics().applicationsByStatus().values().stream().filter(Objects::nonNull)
                            .mapToLong(Long::longValue).sum();
        }

        private ZoneId zone() {
            try {
                return ZoneId.of(report.filters().timeZone());
            } catch (RuntimeException invalid) {
                return ZoneId.of(ProfileActivityReportService.DEFAULT_TIME_ZONE);
            }
        }

        private float scale(long value, long maximum, float span) {
            if (value <= 0 || maximum <= 0) return 0;
            return BigDecimal.valueOf(value).multiply(BigDecimal.valueOf(span))
                    .divide(BigDecimal.valueOf(maximum), 4, RoundingMode.HALF_UP).floatValue();
        }

        private String formatChartValue(long value, String title) {
            if (title.toLowerCase(PT_BR).contains("hora")) return formatDuration(value);
            return Long.toString(value);
        }

        private String compactMoney(long cents) {
            BigDecimal amount = BigDecimal.valueOf(cents, 2);
            if (amount.compareTo(BigDecimal.valueOf(1_000_000)) >= 0) {
                return "R$ " + amount.divide(BigDecimal.valueOf(1_000_000), 1, RoundingMode.HALF_UP).toPlainString() + " mi";
            }
            if (amount.compareTo(BigDecimal.valueOf(10_000)) >= 0) {
                return "R$ " + amount.divide(BigDecimal.valueOf(1_000), 1, RoundingMode.HALF_UP).toPlainString() + " mil";
            }
            return formatMoney(cents);
        }

        private void fill(PDPageContentStream stream, float x, float y, float width, float height, Color color) throws IOException {
            stream.setNonStrokingColor(color);
            stream.addRect(x, y, width, height);
            stream.fill();
        }

        private void stroke(PDPageContentStream stream, float x, float y, float width, float height, Color color,
                float lineWidth) throws IOException {
            stream.setStrokingColor(color);
            stream.setLineWidth(lineWidth);
            stream.addRect(x, y, width, height);
            stream.stroke();
        }

        private void line(PDPageContentStream stream, float x1, float y1, float x2, float y2,
                Color color, float width) throws IOException {
            stream.setStrokingColor(color);
            stream.setLineWidth(width);
            stream.moveTo(x1, y1);
            stream.lineTo(x2, y2);
            stream.stroke();
        }

        private void circle(PDPageContentStream stream, float cx, float cy, float diameter, Color color) throws IOException {
            float radius = diameter / 2;
            float k = 0.55228475f * radius;
            stream.setNonStrokingColor(color);
            stream.moveTo(cx + radius, cy);
            stream.curveTo(cx + radius, cy + k, cx + k, cy + radius, cx, cy + radius);
            stream.curveTo(cx - k, cy + radius, cx - radius, cy + k, cx - radius, cy);
            stream.curveTo(cx - radius, cy - k, cx - k, cy - radius, cx, cy - radius);
            stream.curveTo(cx + k, cy - radius, cx + radius, cy - k, cx + radius, cy);
            stream.fill();
        }

        private void text(PDPageContentStream stream, PDType0Font font, float size, Color color,
                float x, float y, String value) throws IOException {
            String clean = safeText(value);
            if (clean.isEmpty()) return;
            stream.beginText();
            stream.setFont(font, size);
            stream.setNonStrokingColor(color);
            stream.newLineAtOffset(x, y);
            stream.showText(clean);
            stream.endText();
        }

        private void rightText(PDPageContentStream stream, PDType0Font font, float size, Color color,
                float rightX, float y, String value) throws IOException {
            text(stream, font, size, color, rightX - font.getStringWidth(safeText(value)) * size / 1000f, y, value);
        }

        private void centerText(PDPageContentStream stream, PDType0Font font, float size, Color color,
                float centerX, float y, String value) throws IOException {
            text(stream, font, size, color, centerX - font.getStringWidth(safeText(value)) * size / 2000f, y, value);
        }

        private void wrappedText(PDPageContentStream stream, PDType0Font font, float size, Color color,
                float x, float y, String value, float maxWidth, float lineHeight, int maxLines) throws IOException {
            List<String> lines = wrap(value, font, size, maxWidth);
            int shown = Math.min(lines.size(), maxLines);
            for (int i = 0; i < shown; i++) {
                String valueLine = lines.get(i);
                if (i == maxLines - 1 && lines.size() > maxLines) valueLine = ellipsize(valueLine, font, size, maxWidth);
                text(stream, font, size, color, x, y - i * lineHeight, valueLine);
            }
        }

        private List<String> wrap(String raw, PDType0Font font, float size, float width) throws IOException {
            String clean = safeText(raw);
            if (clean.isBlank()) return List.of("—");
            List<String> lines = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String word : clean.split(" ")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (font.getStringWidth(candidate) * size / 1000f <= width) {
                    current.setLength(0);
                    current.append(candidate);
                } else if (current.isEmpty()) {
                    List<String> pieces = splitLongWord(word, font, size, width);
                    for (int i = 0; i < pieces.size() - 1; i++) lines.add(pieces.get(i));
                    current.append(pieces.get(pieces.size() - 1));
                } else {
                    lines.add(current.toString());
                    current.setLength(0);
                    if (font.getStringWidth(word) * size / 1000f <= width) current.append(word);
                    else {
                        List<String> pieces = splitLongWord(word, font, size, width);
                        for (int i = 0; i < pieces.size() - 1; i++) lines.add(pieces.get(i));
                        current.append(pieces.get(pieces.size() - 1));
                    }
                }
            }
            if (!current.isEmpty()) lines.add(current.toString());
            return lines.isEmpty() ? List.of("—") : lines;
        }

        private List<String> splitLongWord(String word, PDType0Font font, float size, float width) throws IOException {
            List<String> pieces = new ArrayList<>();
            StringBuilder piece = new StringBuilder();
            for (int codePoint : word.codePoints().toArray()) {
                String character = new String(Character.toChars(codePoint));
                String candidate = piece + character;
                if (!piece.isEmpty() && font.getStringWidth(candidate) * size / 1000f > width) {
                    pieces.add(piece.toString());
                    piece.setLength(0);
                }
                piece.append(character);
            }
            if (!piece.isEmpty()) pieces.add(piece.toString());
            return pieces.isEmpty() ? List.of("…") : pieces;
        }

        private String ellipsize(String value, PDType0Font font, float size, float width) throws IOException {
            String result = value;
            while (!result.isEmpty() && font.getStringWidth(result + "…") * size / 1000f > width) {
                result = result.substring(0, result.offsetByCodePoints(result.length(), -1));
            }
            return result + "…";
        }

        private record Metric(String label, String value, String caption) { }
        private record MetricLayout(List<String> labelLines, List<String> valueLines,
                List<String> captionLines, float valueSize, float height) { }

        private static final class Page {
            private final PDPage page;
            private final PDPageContentStream stream;
            private float y;

            private Page(PDPage page, PDPageContentStream stream, float y) {
                this.page = page;
                this.stream = stream;
                this.y = y;
            }
        }
    }
}
