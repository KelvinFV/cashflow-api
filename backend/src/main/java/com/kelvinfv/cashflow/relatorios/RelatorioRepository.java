package com.kelvinfv.cashflow.relatorios;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Um método por relatório, com as somas feitas no banco. Os períodos vão do primeiro dia (inclusive) ao primeiro dia
 * do mês seguinte (exclusive), sem função sobre t.data no WHERE, para o índice (usuario_id, data) servir.
 * O PostgreSQL soma BIGINT em NUMERIC, então a soma não estoura; o resultado cabe em BIGINT pelos tetos de valor e
 * de quantidade de transações.
 */
@Repository
public class RelatorioRepository {

    private final JdbcClient jdbc;

    public RelatorioRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Vale para cada consulta até o fim da transação: o true é o "local" do set_config. Devolve o limite, em texto. */
    String limitarTempo(int maximoMs) {
        return jdbc.sql("select set_config('statement_timeout', cast(:maximoMs as text), true)")
                .param("maximoMs", maximoMs)
                .query(String.class)
                .single();
    }

    /** Despesas em valor positivo. As anteriores são a soma dos meses de inicioDaMedia até antes de mes. */
    record Totais(long receitas, long despesas, long despesasAnteriores) {
    }

    record GastoPorCategoria(Long categoriaId, String nome, long total, long totalAnterior) {
    }

    record TotaisDoMes(LocalDate mes, long receitas, long despesas) {
    }

    /**
     * Quantos dos :maximo meses anteriores a :mes entram na média: os que terminaram depois da primeira transação do
     * usuário. O n percorre os meses, e cada um termina em :mes menos n meses. Sem transações, a comparação com nulo
     * não conta nenhum.
     */
    int contarMesesDaMedia(YearMonth mes, int maximo, Long usuarioId) {
        return jdbc.sql("""
                select count(*)
                from generate_series(0, :maximo - 1) as n
                where (select min(data) from transacoes where usuario_id = :usuarioId)
                    < cast(:mes as date) - make_interval(months => n)
                """)
                .param("maximo", maximo)
                .param("mes", mes.atDay(1))
                .param("usuarioId", usuarioId)
                .query(Integer.class)
                .single();
    }

    Totais resumo(YearMonth mes, YearMonth inicioDaMedia, Long usuarioId) {
        return jdbc.sql("""
                select
                    cast(coalesce(sum(t.valor_centavos)
                        filter (where t.valor_centavos > 0 and t.data >= :inicio), 0) as bigint) as receitas,
                    cast(coalesce(-sum(t.valor_centavos)
                        filter (where t.valor_centavos < 0 and t.data >= :inicio), 0) as bigint) as despesas,
                    cast(coalesce(-sum(t.valor_centavos)
                        filter (where t.valor_centavos < 0 and t.data < :inicio), 0) as bigint) as despesas_anteriores
                from transacoes t
                where t.usuario_id = :usuarioId and t.data >= :inicioDaMedia and t.data < :mesSeguinte
                """)
                .param("inicio", mes.atDay(1))
                .param("inicioDaMedia", inicioDaMedia.atDay(1))
                .param("mesSeguinte", mes.plusMonths(1).atDay(1))
                .param("usuarioId", usuarioId)
                .query(Totais.class)
                .single();
    }

    /** O LEFT JOIN mantém o gasto sem categoria, e o HAVING tira as categorias que só gastaram nos meses anteriores. */
    List<GastoPorCategoria> gastosPorCategoria(YearMonth mes, YearMonth inicioDaMedia, Long usuarioId) {
        return jdbc.sql("""
                select
                    c.id as categoria_id,
                    c.nome,
                    cast(-sum(t.valor_centavos) filter (where t.data >= :inicio) as bigint) as total,
                    cast(coalesce(-sum(t.valor_centavos)
                        filter (where t.data < :inicio), 0) as bigint) as total_anterior
                from transacoes t
                left join categorias c on c.id = t.categoria_id and c.usuario_id = t.usuario_id
                where t.usuario_id = :usuarioId and t.data >= :inicioDaMedia and t.data < :mesSeguinte
                    and t.valor_centavos < 0
                group by c.id, c.nome
                having count(*) filter (where t.data >= :inicio) > 0
                order by total desc, c.nome, c.id
                """)
                .param("inicio", mes.atDay(1))
                .param("inicioDaMedia", inicioDaMedia.atDay(1))
                .param("mesSeguinte", mes.plusMonths(1).atDay(1))
                .param("usuarioId", usuarioId)
                .query(GastoPorCategoria.class)
                .list();
    }

    /**
     * Soma por mês em uma leitura só; generate_series cria a lista de meses, para os vazios saírem com zero.
     * Os casts para timestamp evitam que o fuso da conexão entre na conta.
     */
    List<TotaisDoMes> evolucao(YearMonth primeiro, YearMonth ultimo, Long usuarioId) {
        return jdbc.sql("""
                with totais as (
                    select
                        date_trunc('month', cast(t.data as timestamp)) as mes,
                        sum(t.valor_centavos) filter (where t.valor_centavos > 0) as receitas,
                        -sum(t.valor_centavos) filter (where t.valor_centavos < 0) as despesas
                    from transacoes t
                    where t.usuario_id = :usuarioId and t.data >= :primeiro and t.data < :mesSeguinte
                    group by 1
                )
                select
                    cast(serie.mes as date) as mes,
                    cast(coalesce(totais.receitas, 0) as bigint) as receitas,
                    cast(coalesce(totais.despesas, 0) as bigint) as despesas
                from generate_series(cast(:primeiro as timestamp), cast(:ultimo as timestamp), interval '1 month')
                    as serie (mes)
                left join totais on totais.mes = serie.mes
                order by serie.mes
                """)
                .param("primeiro", primeiro.atDay(1))
                .param("ultimo", ultimo.atDay(1))
                .param("mesSeguinte", ultimo.plusMonths(1).atDay(1))
                .param("usuarioId", usuarioId)
                .query(TotaisDoMes.class)
                .list();
    }

    /** Só gastos. O array_agg em ordem de data deixa a escrita mais recente na posição 1. */
    List<EstabelecimentoResponse> maioresEstabelecimentos(YearMonth mes, int limite, Long usuarioId) {
        return jdbc.sql("""
                select
                    (array_agg(t.descricao order by t.data desc, t.id desc))[1] as descricao,
                    cast(-sum(t.valor_centavos) as bigint) as total_centavos,
                    count(*) as quantidade
                from transacoes t
                where t.usuario_id = :usuarioId and t.data >= :inicio and t.data < :mesSeguinte
                    and t.valor_centavos < 0
                group by t.descricao_normalizada
                order by total_centavos desc, t.descricao_normalizada
                limit :limite
                """)
                .param("inicio", mes.atDay(1))
                .param("mesSeguinte", mes.plusMonths(1).atDay(1))
                .param("limite", limite)
                .param("usuarioId", usuarioId)
                .query(EstabelecimentoResponse.class)
                .list();
    }
}
