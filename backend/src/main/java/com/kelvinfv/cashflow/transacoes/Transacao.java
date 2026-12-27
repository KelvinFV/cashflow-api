package com.kelvinfv.cashflow.transacoes;

import com.kelvinfv.cashflow.categorias.Categoria;
import com.kelvinfv.cashflow.comum.Textos;
import com.kelvinfv.cashflow.contas.Conta;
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

@Entity
@Table(name = "transacoes")
public class Transacao {

    /** R$ 10 bilhões. Com este teto, um long soma mais de 9 milhões de transações sem estourar. */
    public static final long MAXIMO_CENTAVOS = 1_000_000_000_000L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conta_id", nullable = false, updatable = false)
    private Conta conta;

    @Column(nullable = false, updatable = false)
    private LocalDate data;

    @Column(nullable = false, length = 255)
    private String descricao;

    @Column(name = "descricao_normalizada", nullable = false)
    private String descricaoNormalizada;

    /** Como veio no lançamento. Não muda, para a importação reconhecer a transação mesmo depois de editada. */
    @Column(name = "descricao_original", nullable = false, updatable = false, length = 255)
    private String descricaoOriginal;

    @Column(name = "descricao_original_normalizada", nullable = false, updatable = false)
    private String descricaoOriginalNormalizada;

    /** Negativo é despesa, positivo é receita. */
    @Column(name = "valor_centavos", nullable = false, updatable = false)
    private long valorCentavos;

    /** Nula significa "Sem categoria". */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    /** Escolhida pelo usuário (inclusive "Sem categoria"): as regras não mexem mais. */
    @Column(name = "categoria_manual", nullable = false)
    private boolean categoriaManual;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    protected Transacao() {
    }

    public Transacao(Long usuarioId, Conta conta, LocalDate data, String descricao, long valorCentavos,
            Categoria categoria, boolean categoriaManual, Instant criadoEm) {
        this.usuarioId = usuarioId;
        this.conta = conta;
        this.data = data;
        this.descricaoOriginal = descricao;
        this.descricaoOriginalNormalizada = Textos.normalizar(descricao);
        this.descricao = descricao;
        this.descricaoNormalizada = descricaoOriginalNormalizada;
        this.valorCentavos = valorCentavos;
        this.categoria = categoria;
        this.categoriaManual = categoriaManual;
        this.criadoEm = criadoEm;
    }

    public void descrever(String descricao) {
        this.descricao = descricao;
        this.descricaoNormalizada = Textos.normalizar(descricao);
    }

    public void categorizarManualmente(Categoria categoria) {
        this.categoria = categoria;
        this.categoriaManual = true;
    }

    public Long getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public Conta getConta() {
        return conta;
    }

    public LocalDate getData() {
        return data;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getDescricaoOriginal() {
        return descricaoOriginal;
    }

    public long getValorCentavos() {
        return valorCentavos;
    }

    public Categoria getCategoria() {
        return categoria;
    }

    public boolean isCategoriaManual() {
        return categoriaManual;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
