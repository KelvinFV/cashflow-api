package com.kelvinfv.cashflow.orcamentos;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrcamentoRepository extends JpaRepository<Orcamento, Long> {

    @Query("""
            select o from Orcamento o join fetch o.categoria c
            where o.usuarioId = :usuarioId and o.mes = :mes
            order by c.nome, c.id
            """)
    List<Orcamento> listar(@Param("mes") LocalDate mes, @Param("usuarioId") Long usuarioId);

    @Query("select o from Orcamento o join fetch o.categoria where o.id = :id and o.usuarioId = :usuarioId")
    Optional<Orcamento> buscar(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    /** Uma consulta só para todas as categorias do mês. As que não tiveram gasto não aparecem. */
    @Query(nativeQuery = true, value = """
            select categoria_id as "categoriaId", cast(-sum(valor_centavos) as bigint) as "gastoCentavos"
            from transacoes
            where usuario_id = :usuarioId and data >= :inicio and data < :mesSeguinte
                and valor_centavos < 0 and categoria_id is not null
            group by categoria_id
            """)
    List<GastoDaCategoria> gastosDoMes(@Param("inicio") LocalDate inicio,
            @Param("mesSeguinte") LocalDate mesSeguinte, @Param("usuarioId") Long usuarioId);

    /** Um único DELETE, para que duas exclusões simultâneas deem 204 e 404, sem erro de concorrência. */
    @Modifying
    @Query("delete from Orcamento o where o.id = :id and o.usuarioId = :usuarioId")
    int excluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    /**
     * O ON CONFLICT pula as categorias que já têm orçamento no mês, inclusive os que outra requisição acabou de
     * gravar. O ORDER BY faz duas cópias simultâneas gravarem na mesma ordem, sem deadlock.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into orcamentos (usuario_id, categoria_id, mes, limite_centavos, criado_em)
            select usuario_id, categoria_id, cast(:mes as date), limite_centavos, cast(:criadoEm as timestamptz)
            from orcamentos
            where usuario_id = :usuarioId and mes = :mesAnterior
            order by categoria_id
            on conflict on constraint uk_orcamentos_usuario_mes_categoria do nothing
            """)
    int copiar(@Param("mesAnterior") LocalDate mesAnterior, @Param("mes") LocalDate mes,
            @Param("criadoEm") Instant criadoEm, @Param("usuarioId") Long usuarioId);
}
