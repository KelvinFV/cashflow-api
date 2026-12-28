package com.kelvinfv.cashflow.importacao;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PerfilRepository extends JpaRepository<Perfil, Long> {

    List<Perfil> findByUsuarioIdOrderByNomeAscIdAsc(Long usuarioId);

    Optional<Perfil> findByIdAndUsuarioId(Long id, Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    /** Faz esperar outra criação de perfil do mesmo usuário. Não conflita com as FKs. */
    @Query(nativeQuery = true, value = "select id from usuarios where id = :usuarioId for no key update")
    Optional<Long> bloquearUsuario(@Param("usuarioId") Long usuarioId);

    /** Um único DELETE, para que duas exclusões simultâneas deem 204 e 404, sem erro de concorrência. */
    @Modifying
    @Query("delete from Perfil p where p.id = :id and p.usuarioId = :usuarioId")
    int excluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);
}
