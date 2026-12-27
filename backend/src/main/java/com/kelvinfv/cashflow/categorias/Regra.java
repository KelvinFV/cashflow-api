package com.kelvinfv.cashflow.categorias;

import com.kelvinfv.cashflow.comum.Textos;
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

/** "Se a descrição contém este texto, a categoria é esta." O menor número de prioridade é aplicado primeiro. */
@Entity
@Table(name = "regras")
public class Regra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 200)
    private String texto;

    @Column(name = "texto_normalizado", nullable = false)
    private String textoNormalizado;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @Column(nullable = false)
    private int prioridade;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    protected Regra() {
    }

    public Regra(Long usuarioId, String texto, Categoria categoria, int prioridade, Instant criadoEm) {
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
        alterar(texto, categoria, prioridade);
    }

    public final void alterar(String texto, Categoria categoria, int prioridade) {
        this.texto = texto;
        this.textoNormalizado = Textos.normalizar(texto);
        this.categoria = categoria;
        this.prioridade = prioridade;
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public String getTexto() {
        return texto;
    }

    public String getTextoNormalizado() {
        return textoNormalizado;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public int getPrioridade() {
        return prioridade;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
