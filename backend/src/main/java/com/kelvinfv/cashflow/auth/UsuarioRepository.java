package com.kelvinfv.cashflow.auth;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    /** Usa lower() dos dois lados para casar com o índice único da tabela. */
    @Query("select u from Usuario u where lower(u.email) = lower(:email)")
    Optional<Usuario> buscarPorEmail(@Param("email") String email);

    boolean existsByIdAndVisitanteTrue(Long id);

    /** Os visitantes da demo têm tetos menores, para todos caberem no banco (veja VisitanteService). */
    default int teto(Long usuarioId, int comum, int doVisitante) {
        return existsByIdAndVisitanteTrue(usuarioId) ? doVisitante : comum;
    }

    /**
     * Para os tetos por usuário: faz esperar outra criação do mesmo usuário, que contaria os mesmos registros e
     * passaria do teto. Não conflita com as FKs. É sempre o primeiro bloqueio da transação, antes de categorias.
     */
    @Query(nativeQuery = true, value = "select id from usuarios where id = :usuarioId for no key update")
    Optional<Long> bloquearUsuario(@Param("usuarioId") Long usuarioId);
}
