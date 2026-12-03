package com.portoajuda.aplicacao_osc.service;

import com.portoajuda.aplicacao_osc.admin.AdminAssignmentService;
import com.portoajuda.aplicacao_osc.admin.AdminRbacInvariantService;
import com.portoajuda.aplicacao_osc.dto.request.RequestAtualizarPerfilDTO;
import com.portoajuda.aplicacao_osc.dto.request.RequestUsuarioDTO;
import com.portoajuda.aplicacao_osc.dto.request.RequestCadastroUsuarioDTO;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.repository.AdminAuthChallengeRepository;
import com.portoajuda.aplicacao_osc.repository.CodigoAutenticacaoRepository;
import com.portoajuda.aplicacao_osc.repository.PhoneVerificationChallengeRepository;
import com.portoajuda.aplicacao_osc.repository.RecuperacaoSenhaRepository;
import com.portoajuda.aplicacao_osc.repository.RoleRepository;
import com.portoajuda.aplicacao_osc.repository.UsuarioRepository;
import com.portoajuda.aplicacao_osc.repository.UsuarioAceiteRepository;
import com.portoajuda.aplicacao_osc.segurity.JwtService;
import com.portoajuda.aplicacao_osc.utils.Cpf;
import com.portoajuda.aplicacao_osc.utils.Email;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.mock.web.MockHttpServletRequest;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceAccountDataTest {
    @Mock PasswordEncoder passwordEncoder;
    @Mock UsuarioRepository usuarioRepository;
    @Mock UsuarioAceiteRepository usuarioAceiteRepository;
    @Mock JwtService jwtService;
    @Mock RoleRepository roleRepository;
    @Mock EmailService emailService;
    @Mock SessaoUsuarioService sessaoUsuarioService;
    @Mock SupabaseStorageService supabaseStorageService;
    @Mock ManagedImageCleanupService managedImageCleanup;
    @Mock AdminAuthChallengeRepository adminAuthChallengeRepository;
    @Mock AdminAuthDeliveryQueueService adminAuthDeliveryQueueService;
    @Mock AdminPrivilegedSessionService adminPrivilegedSessionService;
    @Mock AdminAssignmentService adminAssignmentService;
    @Mock AdminRbacInvariantService adminRbacInvariantService;
    @Mock PhoneVerificationChallengeRepository phoneVerificationChallengeRepository;
    @Mock CodigoAutenticacaoRepository codigoAutenticacaoRepository;
    @Mock RecuperacaoSenhaRepository recuperacaoSenhaRepository;
    @Mock AutenticacaoAbusoUsuarioService autenticacaoAbuso;
    @InjectMocks UsuarioService service;

    private Usuario account;

    @BeforeEach
    void setUp() {
        account = new Usuario();
        account.setEmail(new Email("registrado@example.invalid"));
        account.setCpf(new Cpf("01234567890"));
        account.setNomeSocial("Nome anterior");
        account.setTelefone("11999990000");
        account.setCep("01000000");
        account.setAtivo(true);
    }

    @Test
    void profilePatchAcceptsUnchangedEmail() {
        when(usuarioRepository.findById(19)).thenReturn(Optional.of(account));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var saved = service.atualizarPerfil(19,
                new RequestAtualizarPerfilDTO(" REGISTRADO@example.invalid ", "Novo nome social", null, null));
        assertEquals("registrado@example.invalid", saved.getEmail().valor());
        assertEquals("Novo nome social", saved.getNomeSocial());
    }

    @Test
    void profilePatchRejectsCraftedChangeBeforeAnyMutation() {
        when(usuarioRepository.findById(19)).thenReturn(Optional.of(account));
        assertThrows(IllegalArgumentException.class, () -> service.atualizarPerfil(19,
                new RequestAtualizarPerfilDTO("outro@example.invalid", "Nome alterado", null, null)));
        assertEquals("Nome anterior", account.getNomeSocial());
        verify(adminRbacInvariantService, never()).lockEligibilityChanges();
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void legacyPutAlsoRejectsEmailChangeWithoutChangingEmailOrPhone() {
        when(usuarioRepository.findById(19)).thenReturn(Optional.of(account));
        var principal = org.mockito.Mockito.mock(Usuario.class);
        when(principal.getId()).thenReturn(19);
        var request = new RequestUsuarioDTO("01234567890", null, "Nome Civil", null,
                LocalDate.of(1990, 1, 1), "alterado@example.invalid", "PREFIRO_NAO_INFORMAR",
                "11888887777", "SenhaValida1!");

        assertThrows(IllegalArgumentException.class, () -> service.update(request, principal));
        assertEquals("registrado@example.invalid", account.getEmail().valor());
        assertEquals("11999990000", account.getTelefone());
        verify(usuarioRepository, never()).save(any(Usuario.class));
        verify(adminRbacInvariantService, never()).lockEligibilityChanges();
    }

    @Test
    void legacyPutAcceptsUnchangedEmailForCompatibility() {
        when(usuarioRepository.findById(19)).thenReturn(Optional.of(account));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var principal = org.mockito.Mockito.mock(Usuario.class);
        when(principal.getId()).thenReturn(19);
        var request = new RequestUsuarioDTO("01234567890", null, "Nome Civil", null,
                LocalDate.of(1990, 1, 1), " REGISTRADO@example.invalid ", "PREFIRO_NAO_INFORMAR",
                "11999990000", "SenhaValida1!");

        service.update(request, principal);

        assertEquals("registrado@example.invalid", account.getEmail().valor());
        assertEquals("11999990000", account.getTelefone());
        verify(usuarioRepository).save(account);
    }

    @Test
    void removePhotoClearsOnlyTheAuthenticatedUsersReferenceAndSchedulesManagedCleanup() {
        String previous = "https://storage.example/storage/v1/object/public/images/usuarios/19/foto-perfil-00000000-0000-0000-0000-000000000001.png";
        account.setFotoPerfilUrl(previous);
        ReflectionTestUtils.setField(service, "managedImageCleanup", managedImageCleanup);
        when(usuarioRepository.findByIdForUpdate(19)).thenReturn(Optional.of(account));

        service.removerFotoPerfil(19);

        assertEquals(null, account.getFotoPerfilUrl());
        verify(usuarioRepository).save(account);
        verify(managedImageCleanup).afterCommitIfUnreferenced(previous);
    }

    @Test
    void replacingPhotoLocksTheAuthenticatedUserAndSchedulesNewRollbackAndOldPostCommitCleanup() {
        String previous = "https://storage.example/storage/v1/object/public/images/usuarios/19/foto-perfil-00000000-0000-0000-0000-000000000001.png";
        String replacement = "https://storage.example/storage/v1/object/public/images/usuarios/19/foto-perfil-00000000-0000-0000-0000-000000000002.jpg";
        account.setFotoPerfilUrl(previous);
        ReflectionTestUtils.setField(service, "managedImageCleanup", managedImageCleanup);
        when(usuarioRepository.findByIdForUpdate(19)).thenReturn(Optional.of(account));
        when(supabaseStorageService.enviarFotoPerfil(19, new byte[]{1, 2, 3}, "image/jpeg"))
                .thenReturn(replacement);

        assertEquals(replacement, service.atualizarFotoPerfil(19, new byte[]{1, 2, 3}, "image/jpeg"));
        assertEquals(replacement, account.getFotoPerfilUrl());
        verify(usuarioRepository).findByIdForUpdate(19);
        verify(managedImageCleanup).afterRollback(replacement);
        verify(managedImageCleanup).afterCommitIfUnreferenced(previous);
    }

    @Test
    void legacyPutRejectsCpfChangeBecauseCpfIsNotEditableInTheAccountProfile() {
        when(usuarioRepository.findById(19)).thenReturn(Optional.of(account));
        var principal = org.mockito.Mockito.mock(Usuario.class);
        when(principal.getId()).thenReturn(19);
        var request = new RequestUsuarioDTO("52998224725", null, "Nome Civil", null,
                LocalDate.of(1990, 1, 1), "registrado@example.invalid", "PREFIRO_NAO_INFORMAR",
                "11999990000", "SenhaValida1!");

        assertThrows(IllegalArgumentException.class, () -> service.update(request, principal));
        assertEquals("01234567890", account.getCpf().valor());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void knownCpfIsRejectedAsGenericConflict() {
        when(autenticacaoAbuso.permitirCadastro(any())).thenReturn(true);
        when(usuarioRepository.existsByCpf(new Cpf("01234567890"))).thenReturn(true);
        var request = cadastro("012.345.678-90", "Conta Sintética", LocalDate.of(1990, 1, 1),
                "novo@example.invalid", "SenhaValida1!", true, true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.signup(request, "198.51.100.10"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        org.mockito.Mockito.verify(usuarioRepository, never()).saveAndFlush(any(Usuario.class));
    }

    @Test
    void duplicateEmailUsesSameGenericRegistrationConflictWithoutSendingEmail() {
        when(autenticacaoAbuso.permitirCadastro(any())).thenReturn(true);
        when(usuarioRepository.existsByCpf(new Cpf("01234567890"))).thenReturn(false);
        when(usuarioRepository.existsByEmail(new Email("novo@example.invalid"))).thenReturn(true);
        var request = cadastro("01234567890", "Conta Sintética", LocalDate.of(1990, 1, 1),
                "novo@example.invalid", "SenhaValida1!", true, true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.signup(request, "198.51.100.15"));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("Não foi possível concluir o cadastro com os dados informados.", error.getReason());
        verify(usuarioRepository, never()).saveAndFlush(any(Usuario.class));
        verify(emailService, never()).enviarConfirmacaoEmail(any(), any(), any(), any());
    }

    @Test
    void rateLimitedRegistrationStopsBeforeLookingUpOrCreatingAnAccount() {
        when(autenticacaoAbuso.permitirCadastro("198.51.100.16")).thenReturn(false);
        var request = cadastro("01234567890", "Conta Sintética", LocalDate.of(1990, 1, 1),
                "novo@example.invalid", "SenhaValida1!", true, true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.signup(request, "198.51.100.16"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.getStatusCode());
        verify(usuarioRepository, never()).existsByCpf(any());
        verify(usuarioRepository, never()).saveAndFlush(any(Usuario.class));
    }

    @Test
    void concurrentDuplicateCpfConstraintIsTranslatedToControlledConflict() {
        // The repository's real PostgreSQL constraint is exercised separately by the opt-in DB test.
        when(autenticacaoAbuso.permitirCadastro(any())).thenReturn(true);
        when(usuarioRepository.existsByCpf(new Cpf("01234567890"))).thenReturn(false);
        when(usuarioRepository.existsByEmail(new Email("novo@example.invalid"))).thenReturn(false);
        when(roleRepository.findByNome("USUARIO")).thenReturn(Optional.of(new com.portoajuda.aplicacao_osc.entity.Role()));
        when(usuarioRepository.saveAndFlush(any(Usuario.class)))
                .thenThrow(new DataIntegrityViolationException("synthetic unique violation"));
        when(passwordEncoder.encode("SenhaValida1!")).thenReturn("hash");

        var request = cadastro("01234567890", "Conta Sintética", LocalDate.of(1990, 1, 1),
                "novo@example.invalid", "SenhaValida1!", true, true);
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.signup(request, "198.51.100.11"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Test
    void registrationKeepsEmailConfirmationAndPersistsCanonicalCpf() {
        var servletRequest = new MockHttpServletRequest();
        servletRequest.setScheme("http");
        servletRequest.setServerName("localhost");
        servletRequest.setServerPort(8080);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(servletRequest));
        try {
            when(autenticacaoAbuso.permitirCadastro(any())).thenReturn(true);
            when(usuarioRepository.existsByCpf(new Cpf("01234567890"))).thenReturn(false);
            when(usuarioRepository.existsByEmail(new Email("cadastro@example.invalid"))).thenReturn(false);
            when(roleRepository.findByNome("USUARIO"))
                    .thenReturn(Optional.of(new com.portoajuda.aplicacao_osc.entity.Role()));
            when(passwordEncoder.encode("SenhaValida1!")).thenReturn("synthetic-hash");
            when(usuarioRepository.saveAndFlush(any(Usuario.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));
            when(jwtService.generateEmailVerificationToken(any(Usuario.class)))
                    .thenReturn("synthetic-confirmation-token");

            service.signup(cadastro("012.345.678-90", "José da Silva", LocalDate.of(1990, 1, 1),
                    "cadastro@example.invalid", "SenhaValida1!", true, true), "198.51.100.12");

            var captor = org.mockito.ArgumentCaptor.forClass(Usuario.class);
            verify(usuarioRepository, times(1)).saveAndFlush(captor.capture());
            assertEquals("01234567890", captor.getValue().getCpf().valor());
            org.mockito.ArgumentCaptor<Iterable<com.portoajuda.aplicacao_osc.entity.UsuarioAceite>> aceites =
                    org.mockito.ArgumentCaptor.forClass(Iterable.class);
            verify(usuarioAceiteRepository).saveAll(aceites.capture());
            var registros = new java.util.ArrayList<com.portoajuda.aplicacao_osc.entity.UsuarioAceite>();
            aceites.getValue().forEach(registros::add);
            assertEquals(2, registros.size());
            assertEquals("TERMOS_USO", registros.get(0).getTipoDocumento());
            assertEquals(UsuarioService.VERSAO_TERMOS_USO, registros.get(0).getVersaoDocumento());
            assertEquals("POLITICA_PRIVACIDADE", registros.get(1).getTipoDocumento());
            assertEquals(UsuarioService.VERSAO_POLITICA_PRIVACIDADE, registros.get(1).getVersaoDocumento());
            assertEquals("CADASTRO_SELF_SERVICE", registros.get(0).getOrigem());
            assertEquals(registros.get(0).getAceitoEm(), registros.get(1).getAceitoEm());
            verify(emailService).enviarConfirmacaoEmail(any(), any(), any(), any());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void registrationRequiresBothDocumentAcknowledgmentsBeforeAnyWrite() {
        var missingTerms = cadastro("01234567890", "Conta Sintética", LocalDate.of(1990, 1, 1),
                "cadastro@example.invalid", "SenhaValida1!", false, true);
        assertThrows(IllegalArgumentException.class, () -> service.signup(missingTerms, "198.51.100.20"));
        verify(usuarioRepository, never()).saveAndFlush(any(Usuario.class));
        verify(usuarioAceiteRepository, never()).saveAll(any());

        var missingPrivacy = cadastro("01234567890", "Conta Sintética", LocalDate.of(1990, 1, 1),
                "cadastro@example.invalid", "SenhaValida1!", true, false);
        assertThrows(IllegalArgumentException.class, () -> service.signup(missingPrivacy, "198.51.100.20"));
        verify(usuarioRepository, never()).saveAndFlush(any(Usuario.class));
        verify(usuarioAceiteRepository, never()).saveAll(any());
    }

    @Test
    void registrationAppliesTheSharedPasswordPolicyBeforePersistingCredentials() {
        var weak = cadastro("01234567890", "Conta Sintética", LocalDate.of(1990, 1, 1),
                "cadastro@example.invalid", "senha-fraca", true, true);
        assertThrows(IllegalArgumentException.class, () -> service.signup(weak, "198.51.100.21"));
        verify(passwordEncoder, never()).encode(any());
        verify(usuarioRepository, never()).saveAndFlush(any(Usuario.class));
        verify(usuarioAceiteRepository, never()).saveAll(any());
    }

    private RequestCadastroUsuarioDTO cadastro(String cpf, String nome, LocalDate nascimento,
            String email, String senha, boolean termos, boolean privacidade) {
        return new RequestCadastroUsuarioDTO(cpf, null, nome, null, nascimento, email,
                "PREFIRO_NAO_INFORMAR", null, senha, termos, privacidade);
    }
}
