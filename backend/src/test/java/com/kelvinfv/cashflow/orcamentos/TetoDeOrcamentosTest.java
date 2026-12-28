package com.kelvinfv.cashflow.orcamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** O teto por usuário na criação e na cópia, e a ordem dos bloqueios que ele acrescentou. */
class TetoDeOrcamentosTest extends TesteDoPainel {

    private static final LocalDate FEVEREIRO = LocalDate.of(2031, 2, 1);
    private static final YearMonth MES = YearMonth.of(2031, 3);
    private static final String NO_TETO =
            "Você já tem 5.000 orçamentos, o máximo permitido. Exclua um para criar outro.";
    private static final String COPIA_NAO_CABE =
            "A cópia passaria do máximo de 5.000 orçamentos por usuário, e nada foi copiado. "
                    + "Exclua alguns para continuar.";

    @Autowired
    private OrcamentoService orcamentos;

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private DataSource conexoes;

    @Autowired
    private PlatformTransactionManager gerenciador;

    @Test
    void deveCriarSoAteOTeto() throws Exception {
        encherAte(4_999);
        MockHttpServletResponse ultimo = criar(mercado, tokenAna);
        assertThat(ultimo.getStatus()).isEqualTo(201);

        problema(criar(lazer, tokenAna), 409, NO_TETO);
        assertThat(contar("orcamentos")).isEqualTo(5_000);

        String rota = ORCAMENTOS + "/" + idDe(ultimo);
        assertThat(criar(novaCategoria(bia, "Mercado"), tokenBia).getStatus()).isEqualTo(201);
        assertThat(pedir(PUT, rota, campos("limiteCentavos", 2)).getStatus()).isEqualTo(200);
        assertThat(pedir(DELETE, rota, null).getStatus()).isEqualTo(204);
        assertThat(criar(lazer, tokenAna).getStatus()).isEqualTo(201);
    }

    @Test
    void deveCopiarTudoOuNada() throws Exception {
        long doMercado = novoOrcamento(ana, mercado, FEVEREIRO, 100);
        novoOrcamento(ana, lazer, FEVEREIRO, 200);
        encherAte(4_999);
        List<String> antes = fotografiaDoBanco();

        // Falta um para o teto, e a cópia tem dois.
        problema(copiarPara("2031-03"), 409, COPIA_NAO_CABE);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);

        jdbc.update("delete from orcamentos where id = (select min(id) from orcamentos where id > ? and mes < ?)",
                doMercado, FEVEREIRO);
        copiou(copiarPara("2031-03"), 2);
        assertThat(contar("orcamentos")).isEqualTo(5_000);

        // No teto, uma cópia que não tem o que acrescentar continua valendo.
        copiou(copiarPara("2031-03"), 0);
        problema(copiarPara("2031-04"), 409, COPIA_NAO_CABE);
    }

    @Test
    void naoDevePassarDoTetoQuandoCriacaoECopiaSeEncontram() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);
        encherAte(4_999);

        problema(disputar(() -> orcamentos.criar(new OrcamentoRequest(MES, lazer, 1L), ana.getId()),
                () -> copiarPara("2031-03")), 409, COPIA_NAO_CABE);
        assertThat(contar("orcamentos")).isEqualTo(5_000);

        jdbc.update("delete from orcamentos where mes = ?", MES.atDay(1));
        problema(disputar(() -> orcamentos.copiar(MES, ana.getId()), () -> criar(lazer, tokenAna)), 409, NO_TETO);
        assertThat(contar("orcamentos")).isEqualTo(5_000);
    }

    @Test
    void deveCriarSoOsQueCabemComOitoPedidosAoMesmoTempo() throws Exception {
        encherAte(4_997);
        AtomicInteger mes = new AtomicInteger(1);

        List<Integer> status = statusEmParalelo(8, () -> pedir(POST, ORCAMENTOS, campos("mes",
                "2031-0" + mes.getAndIncrement(), "categoriaId", mercado, "limiteCentavos", 1)).getStatus());

        assertThat(status).containsExactly(201, 201, 201, 409, 409, 409, 409, 409);
        assertThat(contar("orcamentos")).isEqualTo(5_000);
    }

    /**
     * A cópia já leu as categorias, e espera uma delas, quando surge outra categoria com orçamento em fevereiro.
     * Essa outra é excluída sem confirmar antes do INSERT, que ainda enxerga o orçamento e espera na FK. Pela API o
     * bloqueio do usuário impede a categoria nova; aqui ela é gravada direto no banco.
     */
    @Test
    void deveDevolver409QuandoUmaCategoriaSomeNoMeioDaCopia() throws Exception {
        novoOrcamento(ana, lazer, FEVEREIRO, 200);

        try (Connection outra = conexoes.getConnection(); Statement comando = outra.createStatement();
                ExecutorService executor = Executors.newSingleThreadExecutor()) {
            outra.setAutoCommit(false);
            comando.execute("select id from categorias where id = " + mercado + " for update");
            Future<MockHttpServletResponse> copia = executor.submit(() -> copiarPara("2031-03"));
            await().pollInterval(Duration.ofMillis(5)).atMost(Duration.ofSeconds(4)).until(() -> jdbc.queryForObject(
                    "select count(*) from pg_locks where not granted", Long.class) > 0);
            long efemera = novaCategoria(ana, "Efêmera");
            novoOrcamento(ana, efemera, FEVEREIRO, 300);

            new TransactionTemplate(gerenciador).executeWithoutResult(transacao -> {
                categorias.excluir(efemera, ana.getId());
                try {
                    outra.rollback();
                } catch (Exception erro) {
                    throw new AssertionError(erro);
                }
                await().pollInSameThread().pollInterval(Duration.ofMillis(5)).atMost(Duration.ofSeconds(4))
                        .until(() -> !bloqueadosPorEstaTransacao().isEmpty());
            });

            problema(copia.get(10, TimeUnit.SECONDS), 409,
                    "As categorias mudaram durante a cópia. Tente de novo.");
        }
        assertThat(jdbc.queryForList("select limite_centavos from orcamentos", Long.class)).containsExactly(200L);
    }

    /** Um deadlock desfeito pelo PostgreSQL também daria 409, por isso a mensagem dele é conferida. */
    @Test
    void naoDeveFormarDeadlockComAsOperacoesQueBloqueiamCategorias() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        for (int rodada = 0; rodada < 10; rodada++) {
            String nome = "Efêmera " + rodada;
            long efemera = novaCategoria(ana, nome);
            novoOrcamento(ana, efemera, FEVEREIRO, 10);
            novaRegra(ana, "feira", efemera, 2);
            String dia = "%02d/03/2031;Feira;-10,00".formatted(rodada + 1);
            List<Callable<MockHttpServletResponse>> pedidos = List.of(
                    () -> copiarPara("2031-03"),
                    () -> criar(efemera, tokenAna),
                    () -> pedir(POST, CATEGORIAS, campos("nome", "Nova " + nome)),
                    () -> pedir(POST, REGRAS, campos("texto", "pix", "categoriaId", efemera, "prioridade", 1)),
                    () -> pedir(DELETE, CATEGORIAS + "/" + efemera, null),
                    () -> pedir(POST, REGRAS + "/reaplicar", null),
                    () -> enviarArquivo(IMPORTACOES, extrato(dia), campos("contaId", conta, "layout", layout()),
                            tokenAna),
                    () -> copiarPara("2031-03"));
            AtomicInteger vez = new AtomicInteger();

            assertThat(statusEmParalelo(pedidos.size(), () -> {
                MockHttpServletResponse resposta = pedidos.get(vez.getAndIncrement()).call();
                assertThat(corpo(resposta)).doesNotContain("em uso por outra operação");
                return resposta.getStatus();
            })).isSubsetOf(200, 201, 204, 404, 409);
        }
    }

    /** Completa com orçamentos em meses antigos, longe dos que os testes usam. */
    private void encherAte(int total) {
        jdbc.update("insert into orcamentos (usuario_id, categoria_id, mes, limite_centavos, criado_em) "
                + "select ?, c.id, date '1900-01-01' + make_interval(months => n), 1, now() "
                + "from generate_series(0, 1499) as n cross join (values (?), (?), (?), (?)) as c (id) "
                + "order by c.id, n limit ?", ana.getId(), mercado, lazer, novaCategoria(ana, "Terceira"),
                novaCategoria(ana, "Quarta"), total - contar("orcamentos"));
        assertThat(contar("orcamentos")).isEqualTo(total);
    }

    private MockHttpServletResponse criar(long categoria, String token) throws Exception {
        return executar(requisicao(POST, ORCAMENTOS, token,
                campos("mes", "2031-03", "categoriaId", categoria, "limiteCentavos", 1)));
    }
}
