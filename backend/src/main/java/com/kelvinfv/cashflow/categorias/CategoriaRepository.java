package com.kelvinfv.cashflow.categorias;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoriaRepository extends JpaRepository<Categoria, Long> {

    List<Categoria> findByUsuarioIdOrderByNomeAscIdAsc(Long usuarioId);

    Optional<Categoria> findByIdAndUsuarioId(Long id, Long usuarioId);

    /** SQL nativo porque o bloqueio do JPA (FOR NO KEY UPDATE) deixaria outra transação passar a usar a categoria. */
    @Query(nativeQuery = true,
            value = "select id from categorias where id = :id and usuario_id = :usuarioId for update")
    Optional<Long> bloquearParaExcluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    long countByUsuarioId(Long usuarioId);

    /**
     * Faz esperar a exclusão de categorias. É o mesmo bloqueio que a FK faz ao gravar, então não atrapalha a
     * importação nem a reaplicação de regras, e na mesma ordem delas (id).
     */
    @Query(nativeQuery = true,
            value = "select id from categorias where usuario_id = :usuarioId order by id for key share")
    List<Long> protegerCategorias(@Param("usuarioId") Long usuarioId);

    /** O mesmo bloqueio, em uma só. */
    @Query(nativeQuery = true,
            value = "select id from categorias where id = :id and usuario_id = :usuarioId for key share")
    Optional<Long> protegerCategoria(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    @Modifying
    @Query(nativeQuery = true, value = """
            update transacoes set categoria_id = null, categoria_manual = false
            where categoria_id = :id and usuario_id = :usuarioId
            """)
    void desvincularTransacoes(@Param("id") Long id, @Param("usuarioId") Long usuarioId);

    @Modifying
    @Query("delete from Categoria c where c.id = :id and c.usuarioId = :usuarioId")
    void excluir(@Param("id") Long id, @Param("usuarioId") Long usuarioId);
}
