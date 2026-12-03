package com.portoajuda.aplicacao_osc.controller;

// import com.portoajuda.aplicacao_osc.dto.response.ResponseUsuarioDTO;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.repository.UsuarioRepository;
import com.portoajuda.aplicacao_osc.segurity.JwtService;
import com.portoajuda.aplicacao_osc.segurity.ClientIpResolver;
import com.portoajuda.aplicacao_osc.segurity.UserAuthenticationDetails;
import com.portoajuda.aplicacao_osc.service.CodigoAutenticacaoService;
import com.portoajuda.aplicacao_osc.service.CodigoAutenticacaoService.LoginPorCodigo;
import com.portoajuda.aplicacao_osc.service.AutenticacaoAbusoUsuarioService;
import com.portoajuda.aplicacao_osc.service.RecuperacaoSenhaService;
import com.portoajuda.aplicacao_osc.service.UsuarioService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriUtils;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.access.prepost.PreAuthorize;
// import com.portoajuda.aplicacao_osc.dto.response.ResponsePerfilUsuarioDTO;

import com.portoajuda.aplicacao_osc.dto.request.RequestAtualizarPerfilDTO;
import com.portoajuda.aplicacao_osc.dto.request.RequestAlterarSenhaDTO;
import com.portoajuda.aplicacao_osc.dto.request.RequestRedefinirSenhaDTO;
import com.portoajuda.aplicacao_osc.dto.request.RequestSolicitarRecuperacaoSenhaDTO;
import jakarta.validation.Valid;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.util.Set;

import com.portoajuda.aplicacao_osc.dto.request.RequestPreferenciasAcessibilidadeDTO;
import com.portoajuda.aplicacao_osc.dto.request.RequestPreferenciaNavegacaoDTO;
import com.portoajuda.aplicacao_osc.dto.response.ResponsePreferenciasAcessibilidadeDTO;
import com.portoajuda.aplicacao_osc.entity.PreferenciasAcessibilidade;
import com.portoajuda.aplicacao_osc.repository.PreferenciasAcessibilidadeRepository;
import com.portoajuda.aplicacao_osc.repository.PreferenciasCausaOngRepository;
import org.springframework.beans.factory.annotation.Autowired;

@RestController
@RequestMapping("/usuario")
@RequiredArgsConstructor
public class UsuarioController {

        private static final String ACCESS_COOKIE = "PA_ACCESS";
        private static final String REFRESH_COOKIE = "PA_REFRESH";

        private final UsuarioRepository usuarioRepository;
        private final JwtService jwtService;
        private final CodigoAutenticacaoService codigoAutenticacaoService;
        private final AutenticacaoAbusoUsuarioService autenticacaoAbuso;
        private final UsuarioService usuarioService;
        private final RecuperacaoSenhaService recuperacaoSenhaService;
        private final ClientIpResolver clientIpResolver;
        private final PreferenciasAcessibilidadeRepository preferenciasAcessibilidadeRepository;
        @Autowired(required = false)
        private PreferenciasCausaOngRepository preferenciasCausaOngRepository;

        @Value("${app.frontend-url}")
        private String frontendUrl;

        @Value("${app.cookies.secure:true}")
        private boolean secureCookies;

        @PostMapping("/reenviar-confirmacao")
        public ResponseEntity<Map<String, String>> reenviarConfirmacao(
                        @RequestBody Map<String, String> requisicao,
                        HttpServletRequest request) {

                String email = requisicao.get("email");

                if (email == null || email.isBlank()) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of(
                                                        "mensagem",
                                                        "Informe um endereço de e-mail válido."));
                }

                try {
                        usuarioService.reenviarConfirmacaoEmail(email.trim(), clientIpResolver.resolve(request));
                } catch (IllegalArgumentException | IllegalStateException e) {
                        // Não revelar se o endereço está cadastrado.
                }

                return ResponseEntity.ok()
                                .cacheControl(org.springframework.http.CacheControl.noStore())
                                .body(Map.of(
                                                "mensagem",
                                                "Se houver uma conta pendente de confirmação, as instruções serão enviadas."));
        }

        @PostMapping("/recuperacao-senha/solicitar")
        public ResponseEntity<Map<String, String>> solicitarRecuperacaoSenha(
                        @Valid @RequestBody RequestSolicitarRecuperacaoSenhaDTO dados,
                        HttpServletRequest request) {
                try {
                        recuperacaoSenhaService.solicitar(dados.email(), clientIpResolver.resolve(request));
                } catch (IllegalStateException ignored) {
                        // Resposta genérica para não revelar cadastro ou configuração de envio.
                } catch (org.springframework.core.task.TaskRejectedException ignored) {
                        // Queue saturation has the same public response as every other address.
                }
                return ResponseEntity.accepted().cacheControl(org.springframework.http.CacheControl.noStore())
                                .body(Map.of("mensagem", "Solicitação recebida. Se houver uma conta elegível, as instruções podem ser encaminhadas. Se não receber uma mensagem, tente novamente mais tarde."));
        }

        @PostMapping("/recuperacao-senha/redefinir")
        public ResponseEntity<?> redefinirSenha(
                        @Valid @RequestBody RequestRedefinirSenhaDTO dados,
                        HttpServletRequest request) {
                boolean redefinida = recuperacaoSenhaService.redefinir(
                                dados.token(), dados.novaSenha(), dados.confirmarSenha(), clientIpResolver.resolve(request));
                if (!redefinida) {
                        return ResponseEntity.badRequest().cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(Map.of("mensagem", "Não foi possível redefinir a senha. Confira o link e os dados informados ou solicite um novo link."));
                }
                return ResponseEntity.ok()
                                .header(HttpHeaders.SET_COOKIE, apagarCookie(ACCESS_COOKIE, "/").toString())
                                .header(HttpHeaders.SET_COOKIE, apagarCookie(REFRESH_COOKIE, "/").toString())
                                .header(HttpHeaders.SET_COOKIE, apagarCookie("PA_ADMIN_SESSION", "/admin").toString())
                                .cacheControl(org.springframework.http.CacheControl.noStore())
                                .body(Map.of("mensagem", "Senha redefinida. Entre novamente com a nova senha."));
        }

        @PostMapping("/alterar-senha")
        public ResponseEntity<?> alterarSenha(
                        @Valid @RequestBody RequestAlterarSenhaDTO dados,
                        Authentication authentication) {
                if (authentication == null || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("mensagem", "Autenticação necessária."));
                }
                if (!(authentication.getDetails() instanceof UserAuthenticationDetails details)
                                || details.sessionId() == null) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Sessão autenticada inválida."));
                }
                try {
                        int usuarioId = Integer.parseInt(authentication.getName());
                        boolean desconectarOutros = dados.desconectarOutrosDispositivos() == null
                                        || dados.desconectarOutrosDispositivos();
                        usuarioService.changePassword(dados.senhaAtual(), dados.novaSenha(),
                                        dados.confirmarSenha(), usuarioId, details.sessionId(), desconectarOutros);
                        return ResponseEntity.ok()
                                        .cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(Map.of("mensagem", desconectarOutros
                                                        ? "Senha alterada. Esta sessão permanece ativa; as demais sessões comuns foram desconectadas."
                                                        : "Senha alterada. Esta sessão permanece ativa; as demais sessões comuns foram mantidas."));
                } catch (NumberFormatException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("mensagem", "Sessão inválida."));
                } catch (org.springframework.security.authentication.BadCredentialsException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("mensagem", e.getMessage()));
                } catch (IllegalArgumentException e) {
                        return ResponseEntity.badRequest().body(Map.of("mensagem", e.getMessage()));
                }
        }

        private ResponseCookie apagarCookie(String nome, String path) {
                return ResponseCookie.from(nome, "").httpOnly(true).secure(secureCookies)
                                .sameSite(secureCookies ? "None" : "Lax").path(path).maxAge(Duration.ZERO).build();
        }

        @GetMapping("/confirmar-email")
        @Transactional
        public ResponseEntity<Void> confirmarEmail(
                        @RequestParam("token") String token) {

                try {
                        String subject = jwtService.extractSubject(token);
                        Integer usuarioId = Integer.valueOf(subject);

                        Usuario usuario = usuarioRepository.findByIdForUpdate(usuarioId)
                                        .orElse(null);

                        if (usuario == null
                                        || !jwtService.validateEmailVerificationToken(token, usuario)) {
                                return redirecionar("erro", null);
                        }

                        // A code is issued only on the first transition. Replayed verification
                        // links must not mint a fresh passwordless login credential.
                        if (usuario.isEmailVerificado()) {
                                return redirecionar("sucesso", null);
                        }

                        usuario.setEmailVerificado(true);
                        usuarioRepository.save(usuario);

                        String codigo = codigoAutenticacaoService.criarCodigo(usuario);

                        return redirecionar("sucesso", codigo);

                } catch (Exception e) {
                        // Em produção, registre a exceção com um logger.
                        return redirecionar("erro", null);
                }
        }

        @PostMapping("/trocar-codigo")
        public ResponseEntity<?> trocarCodigo(
                        @RequestBody Map<String, String> requisicao,
                        HttpServletRequest request) {

                if (!autenticacaoAbuso.registrarTentativaCodigoLoginPorIp(clientIpResolver.resolve(request))) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(Map.of("mensagem", "Código inválido, expirado ou já utilizado."));
                }

                try {
                        String codigo = requisicao.get("codigo");

                        LoginPorCodigo resultado = codigoAutenticacaoService.trocarPorLogin(codigo);

                        ResponseCookie accessCookie = criarCookie(
                                        ACCESS_COOKIE,
                                        resultado.accessToken(),
                                        Duration.ofMinutes(15),
                                        true);

                        // Cookie de sessão: sem Max-Age/Expires.
                        ResponseCookie refreshCookie = criarCookie(
                                        REFRESH_COOKIE,
                                        resultado.refreshToken(),
                                        null,
                                        true);

                        return ResponseEntity.ok()
                                        .header(HttpHeaders.SET_COOKIE, accessCookie.toString())
                                        .header(HttpHeaders.SET_COOKIE, refreshCookie.toString())
                                        .cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(resultado.usuario());

                } catch (Exception e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(Map.of(
                                                        "mensagem",
                                                        "Código inválido, expirado ou já utilizado."));
                }
        }

        private ResponseCookie criarCookie(
                        String nome,
                        String valor,
                        Duration duracao,
                        boolean httpOnly) {

                ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(nome, valor)
                                .httpOnly(httpOnly)
                                .secure(secureCookies)
                                .sameSite("Lax")
                                .path("/");

                if (duracao != null) {
                        builder.maxAge(duracao);
                }

                return builder.build();
        }

        private ResponseEntity<Void> redirecionar(
                        String status,
                        String codigo) {

                String baseUrl = frontendUrl.replaceAll("/+$", "");

                String destino = baseUrl
                                + "/pages/confirmacao-email.html?status="
                                + UriUtils.encodeQueryParam(
                                                status,
                                                StandardCharsets.UTF_8);

                if (codigo != null) {
                        destino += "#codigo="
                                        + UriUtils.encodeFragment(
                                                        codigo,
                                                        StandardCharsets.UTF_8);
                }

                return ResponseEntity.status(HttpStatus.FOUND)
                                .header(
                                                HttpHeaders.LOCATION,
                                                URI.create(destino).toString())
                                .build();
        }

        @GetMapping("/sessao-atual")
        public ResponseEntity<Map<String, Object>> verificarSessaoAtual(
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()) {

                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("autenticado", false));
                }

                return ResponseEntity.ok(Map.of(
                                "autenticado", true,
                                "usuario", authentication.getName(),
                                "autoridades", authentication.getAuthorities()
                                                .stream()
                                                .map(GrantedAuthority::getAuthority)
                                                .toList()));
        }

        @GetMapping("/perfil")
        @Transactional(readOnly = true)
        public ResponseEntity<?> obterPerfil(Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Autenticação necessária."));
                }

                try {
                        Integer usuarioId = Integer.valueOf(authentication.getName());

                        Usuario usuario = usuarioRepository.findById(usuarioId)
                                        .orElse(null);

                        if (usuario == null || !usuario.isEnabled()) {
                                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                                .body(Map.of("mensagem", "Usuário não encontrado ou inativo."));
                        }

                        var perfil = new com.portoajuda.aplicacao_osc.dto.response.ResponsePerfilUsuarioDTO(
                                        usuario.getId(),
                                        usuario.getNome(),
                                        usuario.getNomeSocial(),
                                        usuario.getEmail() == null
                                                        ? null
                                                        : usuario.getEmail().valor(),
                                        usuario.getTelefone(),
                                        usuario.getCep(),
                                        usuario.getDataNascimento(),
                                        usuario.getDataCriacao(),
                                        usuario.getFotoPerfilUrl(),
                                        usuario.getGenero() == null
                                                        ? null
                                                        : usuario.getGenero().name(),
                                        usuario.getAuthorities().stream().anyMatch(authority ->
                                                        "ROLE_ADMIN".equals(authority.getAuthority())),
                                        usuario.isTelefoneVerificado());

                        return ResponseEntity.ok()
                                        .cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(perfil);

                } catch (NumberFormatException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Sessão inválida."));
                }
        }

        @PatchMapping("/perfil")
        @Transactional
        public ResponseEntity<?> atualizarPerfil(
                        @Valid @RequestBody RequestAtualizarPerfilDTO dados,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {

                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Autenticação necessária."));
                }

                try {
                        Integer usuarioId = Integer.valueOf(authentication.getName());

                        Usuario usuario = usuarioService.atualizarPerfil(
                                        usuarioId,
                                        dados);

                        var perfil = new com.portoajuda.aplicacao_osc.dto.response.ResponsePerfilUsuarioDTO(
                                        usuario.getId(),
                                        usuario.getNome(),
                                        usuario.getNomeSocial(),
                                        usuario.getEmail() == null
                                                        ? null
                                                        : usuario.getEmail().valor(),
                                        usuario.getTelefone(),
                                        usuario.getCep(),
                                        usuario.getDataNascimento(),
                                        usuario.getDataCriacao(),
                                        usuario.getFotoPerfilUrl(),
                                        usuario.getGenero() == null
                                                        ? null
                                                        : usuario.getGenero().name(),
                                        usuario.getAuthorities().stream().anyMatch(authority ->
                                                        "ROLE_ADMIN".equals(authority.getAuthority())),
                                        usuario.isTelefoneVerificado());

                        return ResponseEntity.ok()
                                        .cacheControl(
                                                        org.springframework.http.CacheControl.noStore())
                                        .body(perfil);

                } catch (NumberFormatException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Sessão inválida."));

                } catch (IllegalArgumentException | IllegalStateException e) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of("mensagem", e.getMessage()));
                }
        }

        @PostMapping(value = "/foto-perfil", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        public ResponseEntity<?> atualizarFotoPerfil(
                        @RequestParam("foto") MultipartFile foto,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Autenticação necessária."));
                }

                if (foto == null || foto.isEmpty()) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of("mensagem", "Selecione uma imagem."));
                }

                if (foto.getSize() > 10L * 1024 * 1024) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of("mensagem", "A imagem não pode ultrapassar 10 MB."));
                }

                String contentType = foto.getContentType();

                if (contentType == null
                                || !Set.of("image/jpeg", "image/png")
                                                .contains(contentType.toLowerCase(java.util.Locale.ROOT))) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of("mensagem", "Envie a imagem ajustada em formato JPEG ou PNG."));
                }

                try {
                        byte[] arquivo = foto.getBytes();

                        Integer usuarioId = Integer.valueOf(authentication.getName());

                        String url = usuarioService.atualizarFotoPerfil(
                                        usuarioId,
                                        arquivo,
                                        contentType.toLowerCase(java.util.Locale.ROOT));

                        return ResponseEntity.ok()
                                        .cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(Map.of(
                                                        "mensagem", "Foto de perfil atualizada.",
                                                        "fotoPerfilUrl", url));

                } catch (NumberFormatException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Sessão inválida."));

                } catch (IOException e) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of("mensagem", "Não foi possível ler a imagem."));

                } catch (IllegalArgumentException | IllegalStateException e) {
                        return ResponseEntity.badRequest()
                                        .body(Map.of("mensagem", e.getMessage()));

                } catch (org.springframework.web.client.RestClientException e) {
                        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                                        .body(Map.of("mensagem", "Não foi possível enviar a imagem ao armazenamento."));
                }
        }

        @PreAuthorize("isAuthenticated()")
        @DeleteMapping("/foto-perfil")
        public ResponseEntity<Void> removerFotoPerfil(Authentication authentication) {
                if (authentication == null || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
                }
                try {
                        usuarioService.removerFotoPerfil(Integer.valueOf(authentication.getName()));
                        return ResponseEntity.noContent()
                                        .cacheControl(org.springframework.http.CacheControl.noStore()).build();
                } catch (NumberFormatException error) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
                } catch (IllegalArgumentException | IllegalStateException error) {
                        return ResponseEntity.badRequest().build();
                }
        }

        /*
         * =========================================================
         * PREFERÊNCIAS DE ACESSIBILIDADE
         * =========================================================
         */

        @GetMapping("/preferencias")
        @Transactional(readOnly = true)
        public ResponseEntity<?> obterPreferenciasAcessibilidade(
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {

                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Autenticação necessária."));
                }

                try {
                        Integer usuarioId = Integer.valueOf(authentication.getName());

                        Usuario usuario = usuarioRepository.findById(usuarioId)
                                        .orElse(null);

                        if (usuario == null || !usuario.isEnabled()) {
                                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                                .body(Map.of("mensagem", "Usuário não encontrado ou inativo."));
                        }

                        boolean causasDisponiveis = preferenciasCausaOngRepository != null
                                        && preferenciasCausaOngRepository.available();
                        Set<String> causasSalvas = causasDisponiveis
                                        ? preferenciasCausaOngRepository.findByUserId(usuarioId)
                                        : Set.of();
                        ResponsePreferenciasAcessibilidadeDTO resposta = preferenciasAcessibilidadeRepository
                                        .findByUsuario_Id(usuarioId)
                                        .map(preferencias -> ResponsePreferenciasAcessibilidadeDTO.de(
                                                        preferencias, causasSalvas, causasDisponiveis))
                                        .orElseGet(() -> new ResponsePreferenciasAcessibilidadeDTO(
                                                        100, "escuro", false, false, causasSalvas, causasDisponiveis));
                        return ResponseEntity.ok()
                                        .cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body((Object) resposta);

                } catch (NumberFormatException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Sessão inválida."));
                }
        }

        @PutMapping("/preferencias")
        @Transactional
        public ResponseEntity<?> salvarPreferenciasAcessibilidade(
                        @Valid @RequestBody RequestPreferenciasAcessibilidadeDTO dados,
                        Authentication authentication) {

                if (authentication == null
                                || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {

                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Autenticação necessária."));
                }

                try {
                        Integer usuarioId = Integer.valueOf(authentication.getName());

                        Usuario usuario = usuarioRepository.findById(usuarioId)
                                        .orElse(null);

                        if (usuario == null || !usuario.isEnabled()) {
                                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                                .body(Map.of("mensagem", "Usuário não encontrado ou inativo."));
                        }

                        PreferenciasAcessibilidade preferencias = preferenciasAcessibilidadeRepository
                                        .findByUsuario_Id(usuarioId)
                                        .orElseGet(() -> {
                                                PreferenciasAcessibilidade nova = new PreferenciasAcessibilidade();
                                                nova.setUsuario(usuario);
                                                return nova;
                                        });

                        preferencias.setTamanhoFonte(dados.tamanhoFonte());
                        preferencias.setTema(dados.tema());
                        preferencias.setAltoContraste(dados.altoContraste());
                        preferencias.setLibras(dados.libras());
                        if (dados.aplicativoNavegacao() != null) {
                                preferencias.setAplicativoNavegacao(dados.aplicativoNavegacao());
                        }

                        PreferenciasAcessibilidade salvas = preferenciasAcessibilidadeRepository.save(preferencias);

                        boolean causasPersistidas = preferenciasCausaOngRepository != null
                                        && preferenciasCausaOngRepository.available();
                        if (dados.tiposOng() != null && causasPersistidas) {
                                preferenciasCausaOngRepository.replaceForUser(usuarioId, dados.tiposOng());
                        }
                        Set<String> causasSalvas = causasPersistidas
                                        ? preferenciasCausaOngRepository.findByUserId(usuarioId)
                                        : Set.of();

                        return ResponseEntity.ok()
                                        .cacheControl(
                                                        org.springframework.http.CacheControl.noStore())
                                        .body(ResponsePreferenciasAcessibilidadeDTO.de(
                                                        salvas, causasSalvas, causasPersistidas));

                } catch (NumberFormatException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Sessão inválida."));
                }
        }

        @PutMapping("/preferencias/navegacao")
        @Transactional
        public ResponseEntity<?> salvarPreferenciaNavegacao(
                        @Valid @RequestBody RequestPreferenciaNavegacaoDTO dados,
                        Authentication authentication) {
                if (authentication == null || !authentication.isAuthenticated()
                                || authentication instanceof AnonymousAuthenticationToken) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Autenticação necessária."));
                }
                try {
                        Integer usuarioId = Integer.valueOf(authentication.getName());
                        Usuario usuario = usuarioRepository.findById(usuarioId).orElse(null);
                        if (usuario == null || !usuario.isEnabled()) {
                                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                                .body(Map.of("mensagem", "Usuário não encontrado ou inativo."));
                        }
                        PreferenciasAcessibilidade preferencias = preferenciasAcessibilidadeRepository
                                        .findByUsuario_Id(usuarioId).orElseGet(() -> {
                                                PreferenciasAcessibilidade nova = new PreferenciasAcessibilidade();
                                                nova.setUsuario(usuario);
                                                return nova;
                                        });
                        preferencias.setAplicativoNavegacao(dados.aplicativoNavegacao());
                        PreferenciasAcessibilidade salva = preferenciasAcessibilidadeRepository.save(preferencias);
                        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                                        .body(Map.of("aplicativoNavegacao", salva.getAplicativoNavegacao()));
                } catch (NumberFormatException e) {
                        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                                        .body(Map.of("mensagem", "Sessão inválida."));
                }
        }

}
