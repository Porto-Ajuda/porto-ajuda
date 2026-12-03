package com.portoajuda.aplicacao_osc.service;

import static org.junit.jupiter.api.Assertions.*;

import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.Activity;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.CampaignDonationsByNgo;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.Completeness;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.DonationStatistics;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.Filters;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.MonthlyCampaignDonations;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.MonthlyVolunteering;
import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO.Statistics;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ProfileActivityPdfServiceTest {
    private static final Instant GENERATED = Instant.parse("2026-11-24T15:00:00Z");
    private static final String PUBLIC_BASE = "https://www.portoajuda.com.br";

    @Test void pdfOpensAndContainsSummarySectionsAndPortugueseAccents() throws Exception {
        var activity = volunteer(7, "Mutirão de ação comunitária", "Associação São João", true);
        byte[] bytes = service(PUBLIC_BASE).generate(report(List.of(activity), 1, donationStats(1_050L, 800L)), user());

        try (PDDocument document = Loader.loadPDF(bytes)) {
            assertTrue(document.getNumberOfPages() >= 1);
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(text.contains("PORTO AJUDA"));
            assertTrue(text.contains("Relatório de"));
            assertTrue(text.contains("Atividades"));
            assertTrue(text.contains("Resumo do período"));
            assertTrue(text.contains("Status das candidaturas"));
            assertTrue(text.contains("Histórico detalhado"));
            assertTrue(text.contains("Mutirão de ação comunitária"));
            assertTrue(text.contains("Associação São João"));
            assertTrue(text.contains("Concluída"));
            assertTrue(text.contains("Página 1 de"));
        }
    }

    @Test void officialLogoIsEmbeddedAsTheCoverImageWithoutReplacingBrandTitle() throws Exception {
        byte[] bytes = service(PUBLIC_BASE).generate(report(List.of(), 0, donationStats(0L, 0L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            assertTrue(ProfileActivityPdfService.class.getResourceAsStream("/images/logo-night.png") != null);
            boolean found = false;
            for (var name : document.getPage(0).getResources().getXObjectNames()) {
                var object = document.getPage(0).getResources().getXObject(name);
                if (object instanceof PDImageXObject image) {
                    assertEquals(500, image.getWidth());
                    assertEquals(500, image.getHeight());
                    found = true;
                }
            }
            assertTrue(found, "A imagem oficial deve estar incorporada à capa");
            String cover = normalizedText(new PDFTextStripper() {{ setStartPage(1); setEndPage(1); }}.getText(document));
            assertTrue(cover.contains("PORTO AJUDA"));
            assertTrue(cover.contains("Relatório de Atividades"));
        }
    }

    @Test void zeroActivityReportRendersNoDataAndDoesNotCallCampaignSubtotalTheCrossChannelTotal() throws Exception {
        var empty = report(List.of(), 0, donationStats(0L, 0L));
        byte[] bytes = service(PUBLIC_BASE).generate(empty, user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(document.getNumberOfPages() >= 1);
            assertTrue(text.contains("Nenhuma atividade corresponde aos filtros selecionados."), text);
            assertTrue(text.contains("Não há candidaturas de voluntariado para exibir"), text);
            assertTrue(text.contains("Total de doações entre canais: INDISPONÍVEL"));
            assertTrue(text.contains("Subtotal bruto em vaquinhas"));
            assertTrue(text.contains("Nenhuma doação de campanha foi confirmada"));
            assertFalse(text.contains("Doações confirmadas por mês"));
            assertFalse(text.contains("Distribuição por ONG"));
            assertFalse(text.contains("Total geral de doações: R$ 0,00"));
        }
    }

    @Test void populatedCampaignDataKeepsBothDonationChartsAndSeparateGrossAndNetAmounts() throws Exception {
        byte[] bytes = service(PUBLIC_BASE).generate(report(
                List.of(donation(15, "Campanha solidária", "Instituto Comunitário", 2_450L, 1_900L)), 1,
                donationStats(2_450L, 1_900L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(text.contains("Doações confirmadas por mês"));
            assertTrue(text.contains("Distribuição por ONG"));
            assertTrue(text.contains("R$ 24,50"));
            assertTrue(text.contains("R$ 19,00"));
            assertTrue(text.contains("Total de doações entre canais: INDISPONÍVEL"));
        }
    }

    @Test void financialIndicatorsAreNotApplicableWhenTheFilterExcludesDonations() throws Exception {
        var data = report(List.of(volunteer(11, "Apoio", "ONG Exemplo", false)), 1,
                new DonationStatistics("NOT_APPLICABLE", null, null, null, null, "NOT_APPLICABLE"),
                "voluntariado");
        byte[] bytes = service(PUBLIC_BASE).generate(data, user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(text.contains("Não aplicável"));
            assertTrue(text.contains("Não se aplicam ao filtro de voluntariado"));
            assertFalse(text.contains("R$ 0,00"));
        }
    }

    @Test void multipageHistoryRepeatsTableHeadersAndNumbersPages() throws Exception {
        List<Activity> activities = new ArrayList<>();
        for (int i = 1; i <= 90; i++) {
            activities.add(volunteer(i, "Atividade longa de voluntariado número " + i,
                    "Organização Comunitária " + i, false));
        }
        byte[] bytes = service(PUBLIC_BASE).generate(report(activities, activities.size(), donationStats(0L, 0L)), user());

        try (PDDocument document = Loader.loadPDF(bytes)) {
            assertTrue(document.getNumberOfPages() > 2, "Histórico grande deve ser paginado");
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(text.contains("Página 1 de " + document.getNumberOfPages()));
            assertTrue(text.contains("Página " + document.getNumberOfPages() + " de " + document.getNumberOfPages()));
            assertTrue(text.indexOf("Atividade") != text.lastIndexOf("Atividade"),
                    "O cabeçalho da tabela deve reaparecer nas páginas seguintes");
        }
    }

    @Test void longMultilineRowsAndCertificateSectionStayPaginatedAndAreRenderedForReview() throws Exception {
        List<Activity> activities = new ArrayList<>();
        for (int i = 1; i <= 120; i++) {
            String opportunity = "Mutirão comunitário de cuidado e apoio número " + i + " — "
                    + "atividade de atendimento, organização de materiais, acolhimento e suporte local ".repeat(2);
            String ngo = "Associação Comunitária de Apoio Social e Desenvolvimento Sustentável da Região Litorânea " + i;
            activities.add(volunteer(i, opportunity, ngo, i % 17 == 0));
        }
        byte[] bytes = service(PUBLIC_BASE).generate(report(activities, activities.size(), donationStats(0L, 0L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            renderAllPages(document, "history-long");
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(document.getNumberOfPages() > 5);
            assertTrue(text.contains("Mutirão comunitário de cuidado e apoio número 120"));
            assertTrue(text.contains("Associação Comunitária de Apoio Social"));
            assertTrue(text.contains("Acesso aos certificados"));
            assertTrue(text.indexOf("Acesso aos certificados") > text.indexOf("Mutirão comunitário de cuidado e apoio número 120"));
            for (int page = 0; page < document.getNumberOfPages(); page++) {
                String pageText = pageText(document, page + 1);
                assertTrue(pageText.contains("Página " + (page + 1) + " de " + document.getNumberOfPages()));
            }
        }
    }

    @Test void syntheticDonationFixtureRendersEveryPageForVisualReview() throws Exception {
        byte[] bytes = service(PUBLIC_BASE).generate(report(
                List.of(volunteer(31, "Ação de apoio comunitário", "ONG Exemplo", true),
                        donation(32, "Campanha de inverno", "Instituto Comunitário", 5_200L, 4_100L)), 1,
                donationStats(5_200L, 4_100L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            renderAllPages(document, "campaign-data");
        }
    }

    private static void renderAllPages(PDDocument document, String scenario) throws Exception {
        Path directory = Path.of("target", "profile-activity-pdf-review", scenario);
        Files.createDirectories(directory);
        PDFRenderer renderer = new PDFRenderer(document);
        List<BufferedImage> thumbnails = new ArrayList<>();
        for (int i = 0; i < document.getNumberOfPages(); i++) {
            BufferedImage image = renderer.renderImageWithDPI(i, 96, ImageType.RGB);
            ImageIO.write(image, "png", directory.resolve("page-" + (i + 1) + ".png").toFile());
            BufferedImage thumb = renderer.renderImageWithDPI(i, 42, ImageType.RGB);
            thumbnails.add(thumb);
        }
        int columns = 3;
        int rows = (thumbnails.size() + columns - 1) / columns;
        int width = thumbnails.get(0).getWidth();
        int height = thumbnails.get(0).getHeight();
        BufferedImage sheet = new BufferedImage(columns * width, rows * height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = sheet.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for (int i = 0; i < thumbnails.size(); i++) {
            graphics.drawImage(thumbnails.get(i), (i % columns) * width, (i / columns) * height, null);
        }
        graphics.dispose();
        ImageIO.write(sheet, "png", directory.resolve("contact-sheet.png").toFile());
    }

    private static String pageText(PDDocument document, int pageNumber) throws Exception {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(pageNumber);
        stripper.setEndPage(pageNumber);
        return normalizedText(stripper.getText(document));
    }

    @Test void certificateAnnotationTargetsStableAuthenticatedEndpointAndNoSignedStorageUrl() throws Exception {
        byte[] bytes = service(PUBLIC_BASE).generate(report(
                List.of(volunteer(42, "Voluntariado concluído", "ONG Exemplo", true)), 1,
                donationStats(0L, 0L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            List<String> destinations = new ArrayList<>();
            for (var page : document.getPages()) {
                for (var annotation : page.getAnnotations()) {
                    if (annotation instanceof PDAnnotationLink link && link.getAction() instanceof PDActionURI uri) {
                        destinations.add(uri.getURI());
                    }
                }
            }
            assertEquals(List.of(PUBLIC_BASE + "/pages/certificado.html?candidaturaId=42"), destinations);
            assertTrue(destinations.stream().noneMatch(url -> url.contains("storage/v1") || url.contains("token=")));
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(text.contains("Os links exigem uma sessão válida no navegador"));
        }
    }

    @Test void localFrontendBaseProducesStableLocalViewerLink() throws Exception {
        byte[] bytes = service("http://localhost:8080").generate(report(
                List.of(volunteer(21, "ConclusÃ£o", "ONG Exemplo", true)), 1,
                donationStats(0L, 0L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            List<String> destinations = new ArrayList<>();
            for (var page : document.getPages()) {
                for (var annotation : page.getAnnotations()) {
                    if (annotation instanceof PDAnnotationLink link && link.getAction() instanceof PDActionURI uri) {
                        destinations.add(uri.getURI());
                    }
                }
            }
            assertEquals(List.of("http://localhost:8080/pages/certificado.html?candidaturaId=21"), destinations);
        }
    }

    @Test void invalidPublicBaseUsesSafeCertificateFallbackWithoutLink() throws Exception {
        byte[] bytes = service("http://untrusted.example.com").generate(report(
                List.of(volunteer(21, "Conclusão", "ONG Exemplo", true)), 1,
                donationStats(0L, 0L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(text.contains("Disponível no perfil"));
            assertTrue(text.contains("URL pública do aplicativo não está configurada"));
            assertFalse(hasLinks(document));
        }
    }

    @Test void statusChartReservesMeasuredSpaceForShortAndLargeValueLabels() throws Exception {
        var base = report(List.of(volunteer(5, "AÃ§Ã£o comunitÃ¡ria", "ONG Exemplo", false)), 1,
                donationStats(0L, 0L));
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("PENDENTE", 1L);
        counts.put("APROVADA", 12L);
        counts.put("CONCLUIDA", 9_876_543_210L);
        var original = base.statistics();
        var chartStatistics = new Statistics(original.activitiesCount(), counts, original.completedApplications(),
                original.completedVolunteerDurationMinutes(), original.volunteerDurationComplete(),
                original.monthlyVolunteering(), original.monthlyCampaignDonations(),
                original.campaignDonationsByNgo(), original.donations());
        byte[] bytes = service(PUBLIC_BASE).generate(new ProfileActivityReportDTO(
                base.filters(), base.completeness(), chartStatistics, base.activities()), user());

        try (PDDocument document = Loader.loadPDF(bytes)) {
            renderAllPages(document, "status-value-boundaries");
            assertTrue(pageText(document, 3).contains("1"));
            assertTrue(pageText(document, 3).contains("12"));
            assertTrue(pageText(document, 3).contains("9876543210"));
            PDFTextStripper positions = new PDFTextStripper() {
                @Override protected void processTextPosition(org.apache.pdfbox.text.TextPosition position) {
                    if (position.getUnicode() != null && position.getUnicode().chars().allMatch(Character::isDigit)
                            && position.getXDirAdj() > 400 && position.getYDirAdj() < 250) {
                        assertTrue(position.getXDirAdj() + position.getWidthDirAdj() <= PDRectangle.A4.getWidth() - 44 - 8,
                                "Numeric chart labels remain within the right chart padding");
                    }
                    super.processTextPosition(position);
                }
            };
            positions.setStartPage(3);
            positions.setEndPage(3);
            positions.getText(document);
        }
    }

    @Test void campaignValuesAndNgoReceiptsRemainSeparateAndUnavailableCrossChannelTotalIsExplicit() throws Exception {
        byte[] bytes = service(PUBLIC_BASE).generate(report(
                List.of(donation(9, "Campanha solidária", "ONG Exemplo", 1_050L, 800L)), 1,
                donationStats(1_050L, 800L)), user());
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = normalizedText(new PDFTextStripper().getText(document));
            assertTrue(text.contains("R$ 10,50"), "Subtotal bruto do doador deve vir do DTO");
            assertTrue(text.contains("R$ 8,00"), "Recebimento líquido da ONG deve ser separado");
            assertTrue(text.contains("Total de doações entre canais: INDISPONÍVEL"));
            assertTrue(text.contains("Doações diretas não são vinculadas a contas"));
            assertFalse(text.contains("Total geral de doações: R$ 10,50"));
        }
    }

    @Test void rejectsOversizedDtoRatherThanSilentlyTruncating() {
        var huge = new ProfileActivityReportDTO(new Filters("tudo", null, null, null, "America/Sao_Paulo"),
                new Completeness(false, "AVAILABLE", "UNAVAILABLE", "UNAVAILABLE", ""),
                stats(ProfileActivityReportService.MAX_REPORT_RECORDS + 1, donationStats(0L, 0L)),
                java.util.Collections.nCopies((int) ProfileActivityReportService.MAX_REPORT_RECORDS + 1,
                        volunteer(1, "A", "B", false)));
        var error = assertThrows(ResponseStatusException.class, () -> service(PUBLIC_BASE).generate(huge, user()));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.getStatusCode());
    }

    private static ProfileActivityPdfService service(String baseUrl) {
        return new ProfileActivityPdfService(Clock.fixed(GENERATED, ZoneId.of("UTC")), baseUrl);
    }

    private static boolean hasLinks(PDDocument document) throws java.io.IOException {
        for (var page : document.getPages()) {
            for (var annotation : page.getAnnotations()) {
                if (annotation instanceof PDAnnotationLink) return true;
            }
        }
        return false;
    }

    private static String normalizedText(String text) {
        return text.replace('\u00a0', ' ').replaceAll("\\s+", " ").trim();
    }

    private static Usuario user() {
        Usuario user = org.mockito.Mockito.mock(Usuario.class);
        org.mockito.Mockito.when(user.getNomeSocial()).thenReturn("Marina de Exemplo");
        org.mockito.Mockito.when(user.getNome()).thenReturn("Marina de Exemplo");
        return user;
    }

    private static ProfileActivityReportDTO report(List<Activity> activities, long applicationCount,
            DonationStatistics donationStats) {
        return report(activities, applicationCount, donationStats, "tudo");
    }

    private static ProfileActivityReportDTO report(List<Activity> activities, long applicationCount,
            DonationStatistics donationStats, String activityType) {
        Map<String, Long> statuses = new LinkedHashMap<>();
        for (String status : List.of("PENDENTE", "APROVADA", "RECUSADA", "DESISTIU", "CONCLUIDA", "CANCELADA_PELA_ONG")) {
            statuses.put(status, activities.stream().filter(activity -> "voluntariado".equals(activity.type()))
                    .filter(activity -> status.equals(activity.status())).count());
        }
        long volunteerCount = activities.stream().filter(activity -> "voluntariado".equals(activity.type())).count();
        long completed = statuses.get("CONCLUIDA");
        long minutes = activities.stream().filter(activity -> "voluntariado".equals(activity.type()))
                .filter(activity -> activity.volunteerDurationMinutes() != null)
                .mapToLong(Activity::volunteerDurationMinutes).sum();
        long confirmedCampaigns = donationStats.confirmedCampaignDonations() == null
                ? 0 : donationStats.confirmedCampaignDonations();
        return new ProfileActivityReportDTO(new Filters(activityType, 2026, null, null, "America/Sao_Paulo"),
                new Completeness(true, "AVAILABLE", "UNAVAILABLE", "UNAVAILABLE_DIRECT_DONATIONS_UNLINKED",
                        "Doações diretas não conciliadas."),
                new Statistics(activities.size(), statuses, completed, minutes, true,
                        volunteerCount == 0 ? List.of() : List.of(new MonthlyVolunteering("2026-04", volunteerCount, completed, minutes)),
                        donationStats.applicability().equals("NOT_APPLICABLE") ? List.of()
                                : List.of(new MonthlyCampaignDonations("2026-04", donationStats.confirmedCampaignDonations() == null
                                        ? 0 : donationStats.confirmedCampaignDonations(),
                                        donationStats.confirmedGrossAmountCents() == null ? 0 : donationStats.confirmedGrossAmountCents(),
                                        donationStats.confirmedNgoNetAmountCents() == null ? 0 : donationStats.confirmedNgoNetAmountCents())),
                        donationStats.applicability().equals("NOT_APPLICABLE") ? List.of()
                                : donationStats.confirmedCampaignDonations() == null || donationStats.confirmedCampaignDonations() == 0
                                        ? List.of() : List.of(new CampaignDonationsByNgo("ONG Exemplo",
                                                donationStats.confirmedCampaignDonations(), donationStats.confirmedGrossAmountCents(),
                                                donationStats.confirmedNgoNetAmountCents())), donationStats),
                List.copyOf(activities));
    }

    private static Statistics stats(long activityCount, DonationStatistics donations) {
        return new Statistics(activityCount, Map.of(), 0, 0, true, List.of(), List.of(), List.of(), donations);
    }

    private static DonationStatistics donationStats(Long gross, Long ngoNet) {
        return new DonationStatistics("APPLICABLE", 0L, gross == null || gross == 0 ? 0L : 1L, gross, ngoNet,
                "UNAVAILABLE_DIRECT_DONATIONS_UNLINKED");
    }

    private static Activity volunteer(long id, String title, String ngo, boolean certificate) {
        return new Activity("voluntariado", id, null, title, ngo,
                LocalDate.of(2026, 4, 11), null, certificate ? "CONCLUIDA" : "PENDENTE",
                certificate ? LocalDate.of(2026, 4, 18) : null, certificate ? 95L : null,
                certificate, certificate ? "/pages/certificado.html?candidaturaId=" + id : null,
                null, null, null);
    }

    private static Activity donation(long id, String title, String ngo, long gross, long net) {
        return new Activity("doacao", null, id, title, ngo, null,
                Instant.parse("2026-04-19T14:00:00Z"), "SUCCEEDED", null, null,
                null, null, true, gross, net);
    }
}
