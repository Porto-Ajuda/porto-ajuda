package com.portoajuda.aplicacao_osc.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "sessoes_usuario_refresh_consumidos")
@Getter
@Setter
@NoArgsConstructor
public class RefreshTokenConsumido {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sessao_id", nullable = false)
    private SessaoUsuario sessao;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "consumido_em", nullable = false, updatable = false)
    private Instant consumidoEm;

    public RefreshTokenConsumido(SessaoUsuario sessao, String tokenHash, Instant consumidoEm) {
        this.sessao = sessao;
        this.tokenHash = tokenHash;
        this.consumidoEm = consumidoEm;
    }
}
