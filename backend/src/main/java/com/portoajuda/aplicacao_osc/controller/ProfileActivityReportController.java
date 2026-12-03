package com.portoajuda.aplicacao_osc.controller;

import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.service.ProfileActivityPdfService;
import com.portoajuda.aplicacao_osc.service.ProfileActivityReportService;
import com.portoajuda.aplicacao_osc.service.ProfileActivityReportService.ActivityType;
import java.time.DateTimeException;
import java.time.ZoneId;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class ProfileActivityReportController {
    private final ProfileActivityReportService reportService;
    private final ProfileActivityPdfService pdfService;

    public ProfileActivityReportController(ProfileActivityReportService reportService,
            ProfileActivityPdfService pdfService) {
        this.reportService = reportService;
        this.pdfService = pdfService;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/usuario/relatorios/registro")
    public ResponseEntity<ProfileActivityReportDTO> report(
            @AuthenticationPrincipal Usuario authenticatedUser,
            @RequestParam(defaultValue = "tudo") String activityType,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer day,
            @RequestParam(defaultValue = ProfileActivityReportService.DEFAULT_TIME_ZONE) String timeZone) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(reportService.generate(authenticatedUser, filter(activityType, year, month, day, timeZone)));
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping(value = "/usuario/relatorios/registro/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadPdf(
            @AuthenticationPrincipal Usuario authenticatedUser,
            @RequestParam(defaultValue = "tudo") String activityType,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Integer day,
            @RequestParam(defaultValue = ProfileActivityReportService.DEFAULT_TIME_ZONE) String timeZone) {
        ProfileActivityReportDTO report = reportService.generate(authenticatedUser,
                filter(activityType, year, month, day, timeZone));
        byte[] pdf = pdfService.generate(report, authenticatedUser);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"porto-ajuda-relatorio.pdf\"")
                .cacheControl(CacheControl.noStore())
                .body(pdf);
    }

    private ProfileActivityReportService.Filter filter(String activityType, Integer year, Integer month,
            Integer day, String timeZone) {
        ZoneId zone;
        try {
            zone = ZoneId.of(timeZone);
        } catch (DateTimeException invalidZone) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fuso horário inválido.");
        }
        return new ProfileActivityReportService.Filter(ActivityType.parse(activityType), year, month, day, zone);
    }
}
