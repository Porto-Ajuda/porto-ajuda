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
@Table(name = "usuario_aceites")
@Getter
@Setter
@NoArgsConstructor
public class UsuarioAceite {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "usuario_id", nullable = true)
    private Usuario usuario;

    @Column(name = "tipo_documento", nullable = false, length = 32)
    private String tipoDocumento;

    @Column(name = "versao_documento", nullable = false, length = 64)
    private String versaoDocumento;

    @Column(name = "aceito_em", nullable = false, updatable = false)
    private Instant aceitoEm;

    @Column(name = "origem", nullable = false, length = 40, updatable = false)
    private String origem;

    public UsuarioAceite(Usuario usuario, String tipoDocumento, String versaoDocumento,
            Instant aceitoEm, String origem) {
        this.usuario = usuario;
        this.tipoDocumento = tipoDocumento;
        this.versaoDocumento = versaoDocumento;
        this.aceitoEm = aceitoEm;
        this.origem = origem;
    }
}
