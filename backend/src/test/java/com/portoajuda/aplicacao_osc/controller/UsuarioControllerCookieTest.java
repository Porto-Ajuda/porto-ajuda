package com.portoajuda.aplicacao_osc.controller;

import com.portoajuda.aplicacao_osc.repository.PreferenciasAcessibilidadeRepository;
import com.portoajuda.aplicacao_osc.repository.UsuarioRepository;
import com.portoajuda.aplicacao_osc.entity.PreferenciasAcessibilidade;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.dto.request.RequestPreferenciaNavegacaoDTO;
import com.portoajuda.aplicacao_osc.segurity.ClientIpResolver;
import com.portoajuda.aplicacao_osc.segurity.JwtService;
import com.portoajuda.aplicacao_osc.service.AutenticacaoAbusoUsuarioService;
import com.portoajuda.aplicacao_osc.service.CodigoAutenticacaoService;
import com.portoajuda.aplicacao_osc.service.RecuperacaoSenhaService;
import com.portoajuda.aplicacao_osc.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class UsuarioControllerCookieTest {
    @Mock UsuarioRepository usuarioRepository;
    @Mock JwtService jwtService;
    @Mock CodigoAutenticacaoService codigoAutenticacaoService;
    @Mock AutenticacaoAbusoUsuarioService autenticacaoAbuso;
    @Mock UsuarioService usuarioService;
    @Mock RecuperacaoSenhaService recuperacaoSenhaService;
    @Mock ClientIpResolver clientIpResolver;
    @Mock PreferenciasAcessibilidadeRepository preferenciasAcessibilidadeRepository;
    @InjectMocks UsuarioController controller;

    @Test
    void codeLoginEmitsOneAccessAndOneRefreshCookieWithSecureAttributes() {
        ReflectionTestUtils.setField(controller, "secureCookies", true);
        when(clientIpResolver.resolve(any(HttpServletRequest.class))).thenReturn("198.51.100.25");
        when(autenticacaoAbuso.registrarTentativaCodigoLoginPorIp("198.51.100.25")).thenReturn(true);
        when(codigoAutenticacaoService.trocarPorLogin("fixture-code"))
                .thenReturn(new CodigoAutenticacaoService.LoginPorCodigo(
                        "synthetic-access", "synthetic-refresh", 991L, null));

        var response = controller.trocarCodigo(Map.of("codigo", "fixture-code"),
                org.mockito.Mockito.mock(HttpServletRequest.class));

        assertEquals(HttpStatus.OK, response.getStatusCode());
        var cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertEquals(2, cookies.size());
        assertEquals(1, cookies.stream().filter(value -> value.startsWith("PA_ACCESS=")).count());
        assertEquals(1, cookies.stream().filter(value -> value.startsWith("PA_REFRESH=")).count());
        assertTrue(cookies.stream().allMatch(value -> value.contains("HttpOnly")
                && value.contains("Secure") && value.contains("SameSite=Lax")));
    }

    @Test
    void navigationPreferenceUpdatesOnlyTheAuthenticatedAccountPreference() {
        var authentication = mock(org.springframework.security.core.Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getName()).thenReturn("42");
        Usuario user = mock(Usuario.class);
        when(user.isEnabled()).thenReturn(true);
        when(usuarioRepository.findById(42)).thenReturn(java.util.Optional.of(user));
        PreferenciasAcessibilidade existing = new PreferenciasAcessibilidade();
        existing.setTamanhoFonte(130);
        existing.setTema("claro");
        existing.setAltoContraste(true);
        existing.setLibras(true);
        when(preferenciasAcessibilidadeRepository.findByUsuario_Id(42)).thenReturn(java.util.Optional.of(existing));
        when(preferenciasAcessibilidadeRepository.save(any(PreferenciasAcessibilidade.class))).thenAnswer(invocation -> {
            PreferenciasAcessibilidade value = invocation.getArgument(0);
            return value;
        });

        var response = controller.salvarPreferenciaNavegacao(
                new RequestPreferenciaNavegacaoDTO("WAZE"), authentication);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("WAZE", ((Map<?, ?>) response.getBody()).get("aplicativoNavegacao"));
        verify(preferenciasAcessibilidadeRepository).save(org.mockito.ArgumentMatchers.argThat(value ->
                "WAZE".equals(value.getAplicativoNavegacao())
                        && value.getTamanhoFonte() == 130
                        && "claro".equals(value.getTema())
                        && value.isAltoContraste() && value.isLibras()));
    }

    @Test
    void navigationPreferenceRejectsAnonymousRequestsWithoutReadingOrWritingPreferences() {
        var response = controller.salvarPreferenciaNavegacao(
                new RequestPreferenciaNavegacaoDTO("GOOGLE_MAPS"), null);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        org.mockito.Mockito.verifyNoInteractions(preferenciasAcessibilidadeRepository);
        org.mockito.Mockito.verifyNoInteractions(usuarioRepository);
    }
}
