package com.portoajuda.aplicacao_osc.service;

import com.portoajuda.aplicacao_osc.entity.RefreshTokenConsumido;
import com.portoajuda.aplicacao_osc.entity.SessaoUsuario;
import com.portoajuda.aplicacao_osc.entity.Usuario;
import com.portoajuda.aplicacao_osc.repository.RefreshTokenConsumidoRepository;
import com.portoajuda.aplicacao_osc.repository.SessaoUsuarioRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessaoUsuarioRefreshReplayTest {
    @Mock SessaoUsuarioRepository sessoes;
    @Mock RefreshTokenConsumidoRepository consumidos;
    @InjectMocks SessaoUsuarioService service;

    private Usuario usuario;
    private SessaoUsuario sessao;
    private final String refresh = "refresh-fixture-current";

    @BeforeEach
    void setUp() {
        usuario = new Usuario();
        ReflectionTestUtils.setField(usuario, "id", 44);
        usuario.setAtivo(true);
        sessao = new SessaoUsuario(usuario, hash(refresh), Instant.now().minusSeconds(60),
                Instant.now().plusSeconds(3600), false);
        sessao.setId(901L);
    }

    @Test
    void rotatesAndPersistsOnlyTheConsumedTokenHash() throws Exception {
        when(sessoes.findByTokenHash(hash(refresh))).thenReturn(Optional.of(sessao));
        when(sessoes.save(any())).thenAnswer(call -> call.getArgument(0));
        when(consumidos.save(any())).thenAnswer(call -> call.getArgument(0));

        var rotated = service.renovarSessao(refresh).orElseThrow();

        assertNotEquals(refresh, rotated.refreshToken());
        assertNotEquals(hash(refresh), rotated.sessao().getTokenHash());
        var captor = org.mockito.ArgumentCaptor.forClass(RefreshTokenConsumido.class);
        verify(consumidos).save(captor.capture());
        assertEquals(hash(refresh), captor.getValue().getTokenHash());
        assertNotEquals(refresh, captor.getValue().getTokenHash());
    }

    @Test
    void rejectsConsumedTokenDuringConcurrentTabGraceWithoutClearingSession() {
        var consumed = new RefreshTokenConsumido(sessao, hash(refresh), Instant.now().minusSeconds(2));
        when(sessoes.findByTokenHash(hash(refresh))).thenReturn(Optional.empty());
        when(consumidos.findByTokenHash(hash(refresh))).thenReturn(Optional.of(consumed));
        when(sessoes.findByIdForUpdate(901L)).thenReturn(Optional.of(sessao));

        assertThrows(SessaoUsuarioService.RefreshConcorrenteException.class,
                () -> service.renovarSessao(refresh));
        assertFalse(sessao.isRevogada());
        verify(sessoes, never()).save(sessao);
    }

    @Test
    void secondBrowserTabUsingTheJustConsumedTokenDoesNotRevokeTheRotatedSession() {
        when(sessoes.findByTokenHash(hash(refresh)))
                .thenReturn(Optional.of(sessao), Optional.empty());
        when(sessoes.save(any())).thenAnswer(call -> call.getArgument(0));
        when(consumidos.save(any())).thenAnswer(call -> call.getArgument(0));
        when(consumidos.findByTokenHash(hash(refresh))).thenAnswer(call ->
                Optional.of(new RefreshTokenConsumido(sessao, hash(refresh), Instant.now())));
        when(sessoes.findByIdForUpdate(901L)).thenReturn(Optional.of(sessao));

        String nextToken = service.renovarSessao(refresh).orElseThrow().refreshToken();
        assertThrows(SessaoUsuarioService.RefreshConcorrenteException.class,
                () -> service.renovarSessao(refresh));

        assertNotEquals(refresh, nextToken);
        assertFalse(sessao.isRevogada());
    }

    @Test
    void confirmedReplayRevokesOnlyItsSessionAndTheAccessSessionBecomesInvalid() {
        var consumed = new RefreshTokenConsumido(sessao, hash(refresh), Instant.now().minusSeconds(90));
        when(sessoes.findByTokenHash(hash(refresh))).thenReturn(Optional.empty());
        when(consumidos.findByTokenHash(hash(refresh))).thenReturn(Optional.of(consumed));
        when(sessoes.findByIdForUpdate(901L)).thenReturn(Optional.of(sessao));
        when(sessoes.save(sessao)).thenReturn(sessao);
        when(sessoes.findById(901L)).thenReturn(Optional.of(sessao));

        assertTrue(service.renovarSessao(refresh).isEmpty());
        assertTrue(sessao.isRevogada());
        assertTrue(service.buscarSessaoValida(901L).isEmpty());
        verify(sessoes).save(sessao);
    }

    @Test
    void expiredCurrentRefreshIsRejectedAndRevoked() {
        sessao.setExpiraEm(Instant.now().minusSeconds(1));
        when(sessoes.findByTokenHash(hash(refresh))).thenReturn(Optional.of(sessao));
        when(sessoes.save(sessao)).thenReturn(sessao);

        assertTrue(service.renovarSessao(refresh).isEmpty());
        assertTrue(sessao.isRevogada());
    }

    @Test
    void replayHistoryIsScopedToOneSessionAndLogoutStillRevokesAfterRotation() {
        var otherUser = new Usuario();
        otherUser.setAtivo(true);
        var other = new SessaoUsuario(otherUser, hash("other"), Instant.now(),
                Instant.now().plusSeconds(3600), false);
        other.setId(902L);
        var consumed = new RefreshTokenConsumido(sessao, hash(refresh), Instant.now().minusSeconds(90));
        when(sessoes.findByTokenHash(hash(refresh))).thenReturn(Optional.empty());
        when(consumidos.findByTokenHash(hash(refresh))).thenReturn(Optional.of(consumed));
        when(sessoes.findByIdForUpdate(901L)).thenReturn(Optional.of(sessao));
        when(sessoes.save(sessao)).thenReturn(sessao);
        service.renovarSessao(refresh);

        assertTrue(sessao.isRevogada());
        assertFalse(other.isRevogada());
        verify(sessoes).save(sessao);
        verify(sessoes, never()).save(other);
    }

    @Test
    void logoutAfterSuccessfulRotationRevokesThatSession() {
        when(sessoes.findByTokenHash(hash(refresh))).thenReturn(Optional.of(sessao));
        when(sessoes.save(any())).thenAnswer(call -> call.getArgument(0));
        when(consumidos.save(any())).thenAnswer(call -> call.getArgument(0));
        when(sessoes.findByIdForUpdate(901L)).thenReturn(Optional.of(sessao));

        service.renovarSessao(refresh).orElseThrow();
        service.revogarSessao(901L);

        assertTrue(sessao.isRevogada());
    }

    @Test
    void refreshAndConsumedLookupsUsePessimisticWriteLocksForCrossInstanceSerialization() throws Exception {
        var currentLock = SessaoUsuarioRepository.class.getMethod("findByTokenHash", String.class)
                .getAnnotation(Lock.class);
        var consumedLock = RefreshTokenConsumidoRepository.class.getMethod("findByTokenHash", String.class)
                .getAnnotation(Lock.class);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, currentLock.value());
        assertEquals(LockModeType.PESSIMISTIC_WRITE, consumedLock.value());
    }

    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
