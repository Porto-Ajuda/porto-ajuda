package com.portoajuda.aplicacao_osc.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.fasterxml.jackson.databind.JsonNode;
import com.portoajuda.aplicacao_osc.enums.StatusDoacao;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A direct donation may be an older PIX record or a newer Stripe checkout.
 * Keep the historical PIX columns mapped and nullable for Stripe-created rows.
 */
@Entity
@Table(name = "doacoes")
@Getter
@Setter
public class Doacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "id_post")
    private Post post;

    @ManyToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @ManyToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "id_osc", nullable = false)
    private Osc osc;

    @Column(name = "valor", nullable = false, precision = 10, scale = 2)
    private BigDecimal valor;

    @Column(name = "mensagem", columnDefinition = "TEXT")
    private String mensagem;

    @Column(name = "status", nullable = false)
    @Enumerated(EnumType.STRING)
    private StatusDoacao status;

    @CreationTimestamp
    @Column(name = "data_criacao", nullable = false, updatable = false)
    private LocalDateTime dataCriacao;

    @CreationTimestamp
    @Column(name = "data_pag", nullable = false, updatable = false)
    private LocalDateTime dataPag;

    @Column(name = "txid", length = 64, unique = true)
    private String txid;

    @Column(name = "end2end_id", length = 40, unique = true)
    private String endToEndId;

    @Column(name = "pix_copia_cola", columnDefinition = "TEXT")
    private String pixCopiaCola;

    @Column(name = "qrcode", columnDefinition = "TEXT")
    private String qrcode;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_webhook", columnDefinition = "jsonb")
    private JsonNode payload;

    @Column(name = "stripe_session_id", length = 255, unique = true)
    private String stripeSessionId;

    @Column(name = "stripe_payment_intent_id", length = 255, unique = true)
    private String stripePaymentIntentId;

    @Column(name = "stripe_account_id", length = 255)
    private String stripeAccountId;

    @Column(name = "stripe_livemode", nullable = false)
    private boolean stripeLivemode;
}
