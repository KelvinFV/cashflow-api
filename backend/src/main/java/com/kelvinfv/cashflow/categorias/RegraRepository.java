package com.kelvinfv.cashflow.categorias;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegraRepository extends JpaRepository<Regra, Long> {

    @Query("select r from Regra r join fetch r.categoria where r.usuarioId = :usuarioId order by r.prioridade, r.id")
    List<Regra> listarEmOrdem(@Param("usuarioId") Long usuarioId);

    @Query("select r from Regra r join fetch r.categoria where r.id = :id and r.usuarioId = :usuarioId")
    Optional<Regra> buscar(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    @Modifying
    @Query("delete from Regra r where r.id = :id and r.usuarioId = :usuarioId")
    int excluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    /** Faz esperar outra criação de regra do mesmo usuário. Não conflita com as FKs nem com a reaplicação. */
    @Query(nativeQuery = true, value = "select id from usuarios where id = :usuarioId for no key update")
    Optional<Long> bloquearUsuario(@Param("usuarioId") Long usuarioId);

    /** Devolve false na hora se outra transação já reservou. É liberada no fim da transação. */
    @Query(nativeQuery = true, value = "select pg_try_advisory_xact_lock(:usuarioId)")
    boolean reservarReaplicacao(@Param("usuarioId") Long usuarioId);

    /** Vale só até o fim da transação (set local). */
    @Modifying
    @Query(nativeQuery = true, value = "set local lock_timeout = '2s'")
    void limitarEsperaPorBloqueio();

    /**
     * Dá ao próximo comando só o tempo que resta à transação, contado desde o início dela (now()). O true final é
     * o "local" do set_config: o limite não passa para quem usar a conexão depois. Devolve o limite, em texto.
     */
    @Query(nativeQuery = true, value = """
            select set_config('statement_timeout', cast(greatest(1, cast(
                :maximoMs - extract(epoch from clock_timestamp() - now()) * 1000 as integer)) as text), true)
            """)
    String limitarTempo(@Param("maximoMs") int maximoMs);

    @Query(nativeQuery = true,
            value = "select count(*) from transacoes where usuario_id = :usuarioId and not categoria_manual")
    long contarNaoManuais(@Param("usuarioId") Long usuarioId);

    /** Faz esperar a exclusão de categorias, sem travar as transações. */
    @Query(nativeQuery = true,
            value = "select id from categorias where usuario_id = :usuarioId order by id for no key update")
    List<Long> bloquearCategorias(@Param("usuarioId") Long usuarioId);

    /**
     * O DISTINCT ON fica com a primeira regra que casa em cada transação; strpos trata % e _ como texto comum.
     * O "not t.categoria_manual" de fora é conferido de novo pelo PostgreSQL se a linha acabou de ser editada
     * por outra transação, por isso uma edição manual simultânea nunca é sobrescrita.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            update transacoes t
            set categoria_id = escolhida.categoria_id
            from (
                select distinct on (a.id) a.id, r.categoria_id
                from transacoes a
                join regras r on r.usuario_id = a.usuario_id
                    and (strpos(a.descricao_original_normalizada, r.texto_normalizado) > 0
                        or strpos(a.descricao_normalizada, r.texto_normalizado) > 0)
                where a.usuario_id = :usuarioId and not a.categoria_manual
                order by a.id, r.prioridade, r.id
            ) escolhida
            where t.id = escolhida.id
                and t.usuario_id = :usuarioId
                and not t.categoria_manual
                and t.categoria_id is distinct from escolhida.categoria_id
            """)
    int reaplicar(@Param("usuarioId") Long usuarioId);
}
