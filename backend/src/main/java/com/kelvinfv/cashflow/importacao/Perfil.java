package com.kelvinfv.cashflow.importacao;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** O layout do CSV de um banco e o cabeçalho que o identifica, salvos para as próximas importações. */
@Entity
@Table(name = "perfis_de_importacao")
public class Perfil {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(nullable = false, length = 60)
    private String nome;

    @Embedded
    private Layout layout;

    /** Os nomes das colunas do arquivo, em um array do PostgreSQL: um nome pode conter qualquer separador. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "varchar(255)[]")
    private List<String> cabecalho;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    protected Perfil() {
    }

    public Perfil(Long usuarioId, String nome, Layout layout, List<String> cabecalho, Instant criadoEm) {
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
        alterar(nome, layout, cabecalho);
    }

    public final void alterar(String nome, Layout layout, List<String> cabecalho) {
        this.nome = nome;
        this.layout = layout;
        this.cabecalho = cabecalho;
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

    public Layout getLayout() {
        return layout;
    }

    /** Nulo se o layout não tem cabeçalho. */
    public List<String> getCabecalho() {
        return cabecalho;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }
}
