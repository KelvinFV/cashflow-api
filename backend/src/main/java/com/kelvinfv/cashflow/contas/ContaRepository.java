package com.kelvinfv.cashflow.contas;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContaRepository extends JpaRepository<Conta, Long> {

    List<Conta> findByUsuarioIdOrderByNomeAscIdAsc(Long usuarioId);

    Optional<Conta> findByIdAndUsuarioId(Long id, Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    boolean existsByIdAndUsuarioId(Long id, Long usuarioId);

    /**
     * Faz esperar outra importação na mesma conta, e a edição ou exclusão dela. Lançamentos manuais não esperam,
     * porque a chave estrangeira usa um bloqueio compatível com este.
     */
    @Query(nativeQuery = true,
            value = "select id from contas where id = :id and usuario_id = :usuarioId for no key update")
    Optional<Long> bloquearParaImportar(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    /** Um único DELETE, para que duas exclusões simultâneas deem 204 e 404, sem erro de concorrência. */
    @Modifying
    @Query("delete from Conta c where c.id = :id and c.usuarioId = :usuarioId")
    int excluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);
}
