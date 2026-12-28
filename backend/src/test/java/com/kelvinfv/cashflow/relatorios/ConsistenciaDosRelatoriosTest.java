package com.kelvinfv.cashflow.relatorios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.GET;

import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** As consultas de um relatório veem os mesmos dados, e nenhuma pode demorar demais. */
class ConsistenciaDosRelatoriosTest extends TesteDoPainel {

    private static final YearMonth MES = YearMonth.of(2031, 3);

    @Autowired
    private RelatorioService relatorios;

    @Autowired
    private RelatorioRepository repositorio;

    @Autowired
    private PlatformTransactionManager gerenciador;

    @Autowired
    private HikariDataSource pool;

    /**
     * Só a segunda consulta lê categorias. Com essa tabela presa, a contagem dos meses já terminou quando o
     * lançamento de janeiro é confirmado, e a soma vem depois dele: com uma foto por consulta, a média seria 1200.
     */
    @Test
    void naoDeveMisturarAContagemDosMesesComSomasMaisNovas() throws Exception {
        lancar("2031-02-10", -300, mercado);
        lancar("2031-03-10", -500, mercado);

        MockHttpServletResponse gastos = disputar(() -> {
            lancar("2031-01-10", -900, mercado);
            jdbc.execute("lock table categorias in access exclusive mode");
        }, () -> pedir(GET, RELATORIOS + "/gastos-por-categoria?mes=2031-03", null));

        assertThat(gastos.getStatus()).as(corpo(gastos)).isEqualTo(200);
        assertThat(corpo(gastos)).contains("\"totalCentavos\":500,\"mediaCentavos\":300}");
        assertThat(ler(RELATORIOS + "/gastos-por-categoria?mes=2031-03")).contains("\"mediaCentavos\":600}");
    }

    /** As duas consultas do resumo leem a mesma tabela, e as duas ficam com a foto tirada no início da transação. */
    @Test
    void deveResumirComOsDadosDoInicioDaTransacao() throws Exception {
        lancar("2031-02-10", -300, mercado);
        lancar("2031-03-10", -500, mercado);

        MockHttpServletResponse resumo = disputar(() -> {
            jdbc.execute("lock table transacoes in access exclusive mode");
            lancar("2031-01-10", -900, mercado);
        }, () -> pedir(GET, RELATORIOS + "/resumo?mes=2031-03", null));

        assertThat(resumo.getStatus()).as(corpo(resumo)).isEqualTo(200);
        assertThat(corpo(resumo)).contains("\"mediaDespesasCentavos\":300,\"mesesNaMedia\":1");
        assertThat(ler(RELATORIOS + "/resumo?mes=2031-03"))
                .contains("\"mediaDespesasCentavos\":600,\"mesesNaMedia\":2");
    }

    /** O cancelamento dá o mesmo erro do PostgreSQL (57014) que o statement_timeout, sem esperar os 5 s. */
    @ParameterizedTest
    @ValueSource(strings = {"/resumo", "/gastos-por-categoria", "/evolucao", "/maiores-estabelecimentos"})
    void deveDevolver503QuandoAConsultaECancelada(String relatorio) throws Exception {
        MockHttpServletResponse resposta = disputar(
                () -> jdbc.execute("lock table transacoes in access exclusive mode"),
                () -> pedir(GET, RELATORIOS + relatorio + "?mes=2031-03", null),
                () -> bloqueadosPorEstaTransacao().forEach(
                        pid -> jdbc.queryForObject("select pg_cancel_backend(?)", Boolean.class, pid)));

        problema(resposta, 503,
                "A operação demorou demais e foi cancelada, sem alterar nada. Tente de novo mais tarde.");
    }

    @Test
    void deveCancelarAConsultaQuePassaDoLimite() {
        assertThatThrownBy(() -> new TransactionTemplate(gerenciador).executeWithoutResult(transacao -> {
            assertThat(repositorio.limitarTempo(50)).isEqualTo("50ms");
            jdbc.execute("select pg_sleep(5)");
        })).isInstanceOf(QueryTimeoutException.class);
    }

    @Test
    void deveLimitarOTempoDeTodosOsRelatoriosSoDentroDaTransacao() throws Exception {
        List<Runnable> todos = List.of(
                () -> relatorios.resumo(MES, ana.getId()),
                () -> relatorios.gastosPorCategoria(MES, ana.getId()),
                () -> relatorios.evolucao(MES, ana.getId()),
                () -> relatorios.maioresEstabelecimentos(MES, 5, ana.getId()));
        for (Runnable relatorio : todos) {
            new TransactionTemplate(gerenciador).executeWithoutResult(transacao -> {
                relatorio.run();
                assertThat(jdbc.queryForObject("show statement_timeout", String.class)).isEqualTo("5s");
            });
            relatorio.run();
        }

        // Todas as conexões do pool ao mesmo tempo, para incluir as que acabaram de ser usadas.
        List<Connection> conexoes = new ArrayList<>();
        try {
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) {
                conexoes.add(pool.getConnection());
            }
            for (Connection conexao : conexoes) {
                JdbcTemplate direto = new JdbcTemplate(new SingleConnectionDataSource(conexao, true));
                assertThat(direto.queryForObject("show statement_timeout", String.class)).isEqualTo("0");
                assertThat(direto.queryForObject("show transaction_isolation", String.class))
                        .isEqualTo("read committed");
            }
        } finally {
            for (Connection conexao : conexoes) {
                conexao.close();
            }
        }
    }
}
