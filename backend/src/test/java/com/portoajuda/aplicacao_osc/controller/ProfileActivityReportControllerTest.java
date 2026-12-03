package com.portoajuda.aplicacao_osc.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.service.ProfileActivityReportService;
import com.portoajuda.aplicacao_osc.service.ProfileActivityPdfService;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.server.ResponseStatusException;

class ProfileActivityReportControllerTest {
    private final ProfileActivityReportService service = mock(ProfileActivityReportService.class);
    private final ProfileActivityPdfService pdfService = mock(ProfileActivityPdfService.class);
    private final ProfileActivityReportController controller = new ProfileActivityReportController(service, pdfService);

    @Test void endpointRequiresAuthenticationAndUsesOnlyTheAuthenticatedPrincipalForOwnership() {
        var user = mock(Usuario.class);
        var expected = new ProfileActivityReportDTO(null, null, null, List.of());
        when(service.generate(eq(user), any())).thenReturn(expected);

        var response = controller.report(user, "voluntariado", 2026, 4, 2, "America/Sao_Paulo");
        assertSame(expected, response.getBody());
        assertTrue(response.getHeaders().getCacheControl().contains("no-store"));
        var method = assertDoesNotThrow(() -> ProfileActivityReportController.class.getMethod("report",
                Usuario.class, String.class, Integer.class, Integer.class, Integer.class, String.class));
        assertEquals("isAuthenticated()", method.getAnnotation(PreAuthorize.class).value());
        var captor = org.mockito.ArgumentCaptor.forClass(ProfileActivityReportService.Filter.class);
        verify(service).generate(eq(user), captor.capture());
        assertEquals(ProfileActivityReportService.ActivityType.VOLUNTEERING, captor.getValue().activityType());
        assertEquals(ZoneId.of("America/Sao_Paulo"), captor.getValue().zoneId());
    }

    @Test void invalidTimezoneIsRejectedBeforeCallingTheReportService() {
        var user = mock(Usuario.class);
        var error = assertThrows(ResponseStatusException.class,
                () -> controller.report(user, "tudo", null, null, null, "Mars/Olympus"));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(service);
    }

    @Test void pdfDownloadPassesTheSameValidatedFiltersAndSetsPrivateAttachmentHeaders() {
        var user = mock(Usuario.class);
        var report = new ProfileActivityReportDTO(null, null, null, List.of());
        byte[] pdf = new byte[]{'%', 'P', 'D', 'F'};
        when(service.generate(eq(user), any())).thenReturn(report);
        when(pdfService.generate(report, user)).thenReturn(pdf);

        var response = controller.downloadPdf(user, "doacao", 2026, 4, 9, "America/Sao_Paulo");

        assertArrayEquals(pdf, response.getBody());
        assertEquals("application/pdf", response.getHeaders().getContentType().toString());
        assertEquals("attachment; filename=\"porto-ajuda-relatorio.pdf\"",
                response.getHeaders().getFirst("Content-Disposition"));
        assertTrue(response.getHeaders().getCacheControl().contains("no-store"));
        var captor = org.mockito.ArgumentCaptor.forClass(ProfileActivityReportService.Filter.class);
        verify(service).generate(eq(user), captor.capture());
        assertEquals(ProfileActivityReportService.ActivityType.DONATIONS, captor.getValue().activityType());
        assertEquals(2026, captor.getValue().year());
        assertEquals(4, captor.getValue().month());
        assertEquals(9, captor.getValue().day());
        assertEquals(ZoneId.of("America/Sao_Paulo"), captor.getValue().zoneId());
        verify(pdfService).generate(report, user);
    }

    @Test void pdfEndpointDeclaresAuthenticationAndRejectsMissingPrincipalThroughReportService() throws Exception {
        var method = ProfileActivityReportController.class.getMethod("downloadPdf",
                Usuario.class, String.class, Integer.class, Integer.class, Integer.class, String.class);
        assertEquals("isAuthenticated()", method.getAnnotation(PreAuthorize.class).value());

        var realReportService = new ProfileActivityReportService(
                mock(com.portoajuda.aplicacao_osc.repository.CandidaturasVoluntariadoRepository.class),
                mock(com.portoajuda.aplicacao_osc.repository.CampaignDonationReportRepository.class));
        var guardedController = new ProfileActivityReportController(realReportService, pdfService);
        var error = assertThrows(ResponseStatusException.class,
                () -> guardedController.downloadPdf(null, "tudo", null, null, null, "America/Sao_Paulo"));
        assertEquals(401, error.getStatusCode().value());
        verifyNoInteractions(pdfService);
    }
}
