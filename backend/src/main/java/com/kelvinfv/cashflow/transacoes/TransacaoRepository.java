package com.kelvinfv.cashflow.transacoes;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransacaoRepository extends JpaRepository<Transacao, Long>, JpaSpecificationExecutor<Transacao> {

    /** Conta e categoria vêm na mesma consulta. O filtro por usuário está em TransacaoService.filtrar. */
    @Override
    @EntityGraph(attributePaths = {"conta", "categoria"})
    Page<Transacao> findAll(Specification<Transacao> filtro, Pageable pagina);

    @EntityGraph(attributePaths = {"conta", "categoria"})
    Optional<Transacao> findByIdAndUsuarioId(Long id, Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    /** Bloqueia a linha, para a edição e a reaplicação das regras acontecerem uma depois da outra. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Transacao t where t.id = :id and t.usuarioId = :usuarioId")
    Optional<Transacao> buscarParaEditar(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    /** Um único DELETE, para que duas exclusões simultâneas deem 204 e 404, sem erro de concorrência. */
    @Modifying
    @Query("delete from Transacao t where t.id = :id and t.usuarioId = :usuarioId")
    int excluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);
}
