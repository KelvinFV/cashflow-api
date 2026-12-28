package com.kelvinfv.cashflow.orcamentos;

import com.kelvinfv.cashflow.categorias.Categoria;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

/** Quanto o usuário pretende gastar em uma categoria em um mês. */
@Entity
@Table(name = "orcamentos")
public class Orcamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false, updatable = false)
    private Categoria categoria;

    /** Sempre o primeiro dia do mês. */
    @Column(nullable = false, updatable = false)
    private LocalDate mes;

    @Column(name = "limite_centavos", nullable = false)
    private long limiteCentavos;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    protected Orcamento() {
    }

    public Orcamento(Long usuarioId, Categoria categoria, YearMonth mes, long limiteCentavos, Instant criadoEm) {
        this.usuarioId = usuarioId;
        this.categoria = categoria;
        this.mes = mes.atDay(1);
        this.limiteCentavos = limiteCentavos;
        this.criadoEm = criadoEm;
    }

    public void alterarLimite(long limiteCentavos) {
        this.limiteCentavos = limiteCentavos;
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public YearMonth getMes() {
        return YearMonth.from(mes);
    }

    public long getLimiteCentavos() {
        return limiteCentavos;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
