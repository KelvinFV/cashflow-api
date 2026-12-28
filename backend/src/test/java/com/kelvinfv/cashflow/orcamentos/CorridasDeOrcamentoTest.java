package com.kelvinfv.cashflow.orcamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.importacao.ImportacaoRequest;
import com.kelvinfv.cashflow.importacao.ImportacaoService;
import com.kelvinfv.cashflow.importacao.Layout;
import com.kelvinfv.cashflow.importacao.Separador;
import com.kelvinfv.cashflow.importacao.SeparadorDecimal;
import com.kelvinfv.cashflow.limites.Origem;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Orçamentos contra as outras operações, com a ordem forçada por disputar() e responderDurante(). As corridas entre
 * criação, cópia e exclusão da categoria que não estão aqui ficam em OrcamentoTest.
 */
class CorridasDeOrcamentoTest extends TesteDoPainel {

    private static final LocalDate FEVEREIRO = LocalDate.of(2031, 2, 1);
    private static final LocalDate MARCO = LocalDate.of(2031, 3, 1);
    private static final YearMonth MES = YearMonth.of(2031, 3);
    private static final String ALTERADO =
            "O registro foi alterado ou excluído por outra operação. Recarregue e tente de novo.";
    private static final byte[] FEIRA = extrato("10/03/2031;Feira;-10,00");

    @Autowired
    private OrcamentoService orcamentos;

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private ImportacaoService importacoes;

    private long doMercado;

    @BeforeEach
    void criarOrcamento() {
        doMercado = novoOrcamento(ana, mercado, MARCO, 100);
    }

    @Test
    void deveDevolver409AoAlterarOQueAcabouDeSerExcluido() throws Exception {
        problema(disputar(() -> orcamentos.excluir(doMercado, ana.getId()), () -> alterar(200)), 409, ALTERADO);
        problema(alterar(200), 404, "Orçamento não encontrado.");
        assertThat(contar("orcamentos")).isZero();
    }

    @Test
    void deveExcluirOQueAcabouDeSerAlterado() throws Exception {
        assertThat(disputar(() -> alterarPeloService(200), this::excluir).getStatus()).isEqualTo(204);
        assertThat(contar("orcamentos")).isZero();
    }

    @Test
    void deveDevolver404NaSegundaDeDuasExclusoes() throws Exception {
        problema(disputar(() -> orcamentos.excluir(doMercado, ana.getId()), this::excluir), 404,
                "Orçamento não encontrado.");
    }

    @Test
    void deveFicarComAUltimaDeDuasAlteracoes() throws Exception {
        MockHttpServletResponse segunda = disputar(() -> alterarPeloService(200), () -> alterar(300));

        assertThat(segunda.getStatus()).isEqualTo(200);
        assertThat(limitesDe(MARCO)).containsExactly(300L);
    }

    @Test
    void naoDeveRessuscitarOrcamentoDeCategoriaQueAcabouDeSerExcluida() throws Exception {
        problema(disputar(() -> categorias.excluir(mercado, ana.getId()), () -> alterar(200)), 409, ALTERADO);
        assertThat(contar("orcamentos")).isZero();
    }

    @Test
    void deveDevolver404AoExcluirOrcamentoQueSaiuComACategoria() throws Exception {
        problema(disputar(() -> categorias.excluir(mercado, ana.getId()), this::excluir), 404,
                "Orçamento não encontrado.");
    }

    @Test
    void deveExcluirACategoriaDepoisDeAlterarOuExcluirOOrcamento() throws Exception {
        long doLazer = novoOrcamento(ana, lazer, MARCO, 100);

        assertThat(disputar(() -> alterarPeloService(200),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null)).getStatus()).isEqualTo(204);
        assertThat(disputar(() -> orcamentos.excluir(doLazer, ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + lazer, null)).getStatus()).isEqualTo(204);

        assertThat(contar("orcamentos")).isZero();
        assertThat(contar("categorias")).isZero();
    }

    @Test
    void deveApagarOQueFoiCopiadoEnquantoACategoriaEraExcluida() throws Exception {
        novoOrcamento(ana, lazer, FEVEREIRO, 200);
        novoOrcamento(ana, mercado, FEVEREIRO, 300);

        MockHttpServletResponse exclusao = disputar(() -> orcamentos.copiar(MES, ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + lazer, null));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        assertThat(limitesDe(FEVEREIRO)).containsExactly(300L);
        assertThat(limitesDe(MARCO)).containsExactly(100L);
    }

    @Test
    void naoDeveDuplicarQuandoCriacaoECopiaSeEncontram() throws Exception {
        novoOrcamento(ana, lazer, FEVEREIRO, 200);

        copiou(disputar(() -> orcamentos.criar(new OrcamentoRequest(MES, lazer, 999L), ana.getId()),
                () -> copiarPara("2031-03")), 0);
        assertThat(limitesDe(MARCO)).containsExactlyInAnyOrder(100L, 999L);

        jdbc.update("delete from orcamentos where mes = ? and categoria_id = ?", MARCO, lazer);
        problema(disputar(() -> orcamentos.copiar(MES, ana.getId()), () -> pedir(POST, ORCAMENTOS,
                campos("mes", "2031-03", "categoriaId", lazer, "limiteCentavos", 999))), 409,
                "Esta categoria já tem um orçamento neste mês.");
        assertThat(limitesDe(MARCO)).containsExactlyInAnyOrder(100L, 200L);
    }

    @Test
    void deveCopiarDeNovoOQueAcabouDeSerExcluidoDoMes() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 300);

        copiou(disputar(() -> orcamentos.excluir(doMercado, ana.getId()), () -> copiarPara("2031-03")), 1);

        assertThat(limitesDe(MARCO)).containsExactly(300L);
    }

    @Test
    void deveCopiarEImportarAoMesmoTempoSemEsperar() throws Exception {
        novaRegra(ana, "feira", lazer, 1);
        novoOrcamento(ana, lazer, FEVEREIRO, 2_000);

        copiou(responderDurante(this::importar, () -> copiarPara("2031-03")), 1);
        jdbc.update("delete from transacoes");
        jdbc.update("delete from orcamentos where mes = ? and categoria_id = ?", MARCO, lazer);
        MockHttpServletResponse importacao = responderDurante(() -> orcamentos.copiar(MES, ana.getId()),
                () -> enviarArquivo(IMPORTACOES, FEIRA, campos("contaId", conta, "layout", layout()), tokenAna));

        assertThat(importacao.getStatus()).as(corpo(importacao)).isEqualTo(201);
        assertThat(ler(ORCAMENTOS + "?mes=2031-03")).contains("\"limiteCentavos\":2000,\"gastoCentavos\":1000,");
    }

    @Test
    void naoDeveEsperarAsOperacoesDeOutroUsuario() throws Exception {
        long daBia = novaCategoria(bia, "Mercado");
        novoOrcamento(bia, daBia, FEVEREIRO, 700);
        novoOrcamento(ana, lazer, FEVEREIRO, 200);

        copiou(responderDurante(() -> orcamentos.copiar(MES, ana.getId()), () -> executar(
                requisicao(POST, ORCAMENTOS + "/copiar", tokenBia, campos("mes", "2031-03")))), 1);
    }

    /** Sem ordem forçada: qualquer resposta de conflito serve, mas nunca um erro interno nem orçamento repetido. */
    @Test
    void nuncaDeveDevolverErroInternoComTudoAoMesmoTempo() throws Exception {
        for (int rodada = 0; rodada < 5; rodada++) {
            long efemera = novaCategoria(ana, "Efêmera " + rodada);
            novoOrcamento(ana, efemera, FEVEREIRO, 10);
            long orcamento = novoOrcamento(ana, efemera, MARCO.plusMonths(1), 10);
            String rota = ORCAMENTOS + "/" + orcamento;
            List<Callable<MockHttpServletResponse>> pedidos = List.of(
                    () -> copiarPara("2031-03"),
                    () -> copiarPara("2031-05"),
                    () -> pedir(POST, ORCAMENTOS,
                            campos("mes", "2031-03", "categoriaId", efemera, "limiteCentavos", 1)),
                    () -> pedir(PUT, rota, campos("limiteCentavos", 77)),
                    () -> pedir(DELETE, rota, null),
                    () -> pedir(DELETE, CATEGORIAS + "/" + efemera, null),
                    () -> copiarPara("2031-03"),
                    () -> pedir(PUT, rota, campos("limiteCentavos", 88)));
            AtomicInteger vez = new AtomicInteger();

            assertThat(statusEmParalelo(pedidos.size(),
                    () -> pedidos.get(vez.getAndIncrement()).call().getStatus())).isSubsetOf(200, 201, 204, 404, 409);

            assertThat(jdbc.queryForObject("select count(*) from orcamentos where categoria_id = ?", Long.class,
                    efemera)).isZero();
        }
    }

    private MockHttpServletResponse alterar(long limite) throws Exception {
        return pedir(PUT, ORCAMENTOS + "/" + doMercado, campos("limiteCentavos", limite));
    }

    private void alterarPeloService(long limite) {
        orcamentos.alterar(doMercado, new LimiteRequest(limite), ana.getId());
    }

    private MockHttpServletResponse excluir() throws Exception {
        return pedir(DELETE, ORCAMENTOS + "/" + doMercado, null);
    }

    private void importar() {
        Layout layout = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1, 2, null, null,
                false);
        importacoes.importar(() -> FEIRA, new ImportacaoRequest(conta, layout, List.of()), ana.getId(),
                new Origem("203.0.113.1", false));
    }

    private List<Long> limitesDe(LocalDate mes) {
        return jdbc.queryForList("select limite_centavos from orcamentos where mes = ?", Long.class, mes);
    }
}
