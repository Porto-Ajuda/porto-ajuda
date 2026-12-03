package com.portoajuda.aplicacao_osc.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.portoajuda.aplicacao_osc.dto.response.ProfileActivityReportDTO;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.repository.UsuarioRepository;
import com.portoajuda.aplicacao_osc.service.AdminPrivilegedSessionService;
import com.portoajuda.aplicacao_osc.service.SessaoUsuarioService;
import com.portoajuda.aplicacao_osc.controller.AdminSessionCookie;
import com.portoajuda.aplicacao_osc.segurity.ClientIpResolver;
import com.portoajuda.aplicacao_osc.segurity.AdminSessionAuthFilter;
import com.portoajuda.aplicacao_osc.segurity.JwtAuthFilter;
import com.portoajuda.aplicacao_osc.segurity.JwtService;
import com.portoajuda.aplicacao_osc.segurity.SecurityConfiguration;
import com.portoajuda.aplicacao_osc.service.ProfileActivityPdfService;
import com.portoajuda.aplicacao_osc.service.ProfileActivityReportService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(value = ProfileActivityReportController.class, properties = "app.cookies.secure=false")
@Import({SecurityConfiguration.class, JwtAuthFilter.class, AdminSessionAuthFilter.class, ProfileActivityReportController.class})
class ProfileActivityPdfHttpSecurityTest {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private ProfileActivityReportService reportService;
    @MockitoBean private ProfileActivityPdfService pdfService;
    @MockitoBean private AdminPrivilegedSessionService adminPrivilegedSessionService;
    @MockitoBean private ClientIpResolver clientIpResolver;
    @MockitoBean private AdminSessionCookie adminSessionCookie;
    @MockitoBean private UsuarioRepository usuarioRepository;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private SessaoUsuarioService sessaoUsuarioService;

    @Test void unauthenticatedPdfRequestGets401WithoutCallingReportOrRenderer() throws Exception {
        mockMvc.perform(get("/usuario/relatorios/registro/pdf"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(reportService, pdfService);
    }

    @Test void authenticatedPdfRequestUsesPrincipalAndReturnsPrivateAttachment() throws Exception {
        Usuario principal = mock(Usuario.class);
        when(principal.getId()).thenReturn(17);
        when(principal.isEnabled()).thenReturn(true);
        ProfileActivityReportDTO report = new ProfileActivityReportDTO(null, null, null, List.of());
        when(reportService.generate(eq(principal), any())).thenReturn(report);
        when(pdfService.generate(report, principal)).thenReturn(new byte[]{'%', 'P', 'D', 'F'});

        mockMvc.perform(get("/usuario/relatorios/registro/pdf?activityType=voluntariado&year=2026")
                        .with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"porto-ajuda-relatorio.pdf\""))
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(reportService).generate(eq(principal), any());
        verify(pdfService).generate(report, principal);
    }
}
