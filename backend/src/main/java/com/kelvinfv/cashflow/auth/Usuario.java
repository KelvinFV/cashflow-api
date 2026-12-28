package com.kelvinfv.cashflow.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "usuarios")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nome;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 100)
    private String senhaHash;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private Instant criadoEm;

    /** Criado pelo modo demo e apagado pela limpeza. Não entra com e-mail e senha. */
    @Column(nullable = false, updatable = false)
    private boolean visitante;

    protected Usuario() {
    }

    public Usuario(String nome, String email, String senhaHash, Instant criadoEm) {
        this.nome = nome;
        this.email = email;
        this.senhaHash = senhaHash;
        this.criadoEm = criadoEm;
    }

    /** O domínio .invalid é reservado e nunca recebe correio. A senha não é um hash, então nada confere com ela. */
    public static Usuario visitante(Instant criadoEm) {
        Usuario usuario = new Usuario("Visitante", "visitante-" + UUID.randomUUID() + "@demo.invalid", "!", criadoEm);
        usuario.visitante = true;
        return usuario;
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public String getEmail() {
        return email;
    }

    public String getSenhaHash() {
        return senhaHash;
    }

    public Instant getCriadoEm() {
        return criadoEm;
    }

    public boolean isVisitante() {
        return visitante;
    }
}
