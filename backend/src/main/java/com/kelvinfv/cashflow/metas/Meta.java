package com.kelvinfv.cashflow.metas;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;

/** Um valor a juntar até uma data. O guardado é informado pelo usuário, e não calculado das transações. */
@Entity
@Table(name = "metas")
public class Meta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 60)
    private String nome;

    @Column(name = "valor_alvo_centavos", nullable = false)
    private long valorAlvoCentavos;

    @Column(name = "valor_guardado_centavos", nullable = false)
    private long valorGuardadoCentavos;

    @Column(nullable = false)
    private LocalDate prazo;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    protected Meta() {
    }

    public Meta(Long usuarioId, String nome, long valorAlvoCentavos, long valorGuardadoCentavos, LocalDate prazo,
            Instant criadoEm) {
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
        alterar(nome, valorAlvoCentavos, valorGuardadoCentavos, prazo);
    }

    public final void alterar(String nome, long valorAlvoCentavos, long valorGuardadoCentavos, LocalDate prazo) {
        this.nome = nome;
        this.valorAlvoCentavos = valorAlvoCentavos;
        this.valorGuardadoCentavos = valorGuardadoCentavos;
        this.prazo = prazo;
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public String getNome() {
        return nome;
    }

    public long getValorAlvoCentavos() {
        return valorAlvoCentavos;
    }

    public long getValorGuardadoCentavos() {
        return valorGuardadoCentavos;
    }

    public LocalDate getPrazo() {
        return prazo;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
