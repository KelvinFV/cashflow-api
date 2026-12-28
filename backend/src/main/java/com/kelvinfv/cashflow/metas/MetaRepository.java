package com.kelvinfv.cashflow.metas;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MetaRepository extends JpaRepository<Meta, Long> {

    /** As abertas primeiro. */
    @Query("""
            select m from Meta m where m.usuarioId = :usuarioId
            order by case when m.valorGuardadoCentavos >= m.valorAlvoCentavos then 1 else 0 end, m.prazo, m.id
            """)
    List<Meta> listarEmOrdem(@Param("usuarioId") Long usuarioId);

    Optional<Meta> findByIdAndUsuarioId(Long id, Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    /** Um único DELETE, para que duas exclusões simultâneas deem 204 e 404, sem erro de concorrência. */
    @Modifying
    @Query("delete from Meta m where m.id = :id and m.usuarioId = :usuarioId")
    int excluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);
}
