package com.kelvinfv.cashflow.orcamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.categorias.RegraService;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;

class OrcamentoTest extends TesteComTransacoes {

    private static final LocalDate FEVEREIRO = LocalDate.of(2031, 2, 1);
    private static final LocalDate MARCO = LocalDate.of(2031, 3, 1);
    private static final YearMonth MES = YearMonth.of(2031, 3);

    @Autowired
    private OrcamentoService orcamentos;

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private RegraService regras;

    private long conta;
    private long mercado;
    private long lazer;

    @BeforeEach
    void criarContaECategorias() {
        conta = novaConta(ana, "Banco");
        mercado = novaCategoria(ana, "Mercado");
        lazer = novaCategoria(ana, "Lazer");
    }

    @Test
    void deveListarPorNomeComOGastoDoMes() throws Exception {
        long doMercado = novoOrcamento(ana, mercado, MARCO, 10_000);
        long doLazer = novoOrcamento(ana, lazer, MARCO, 5_000);
        novoOrcamento(ana, mercado, FEVEREIRO, 1);
        gastar(LocalDate.of(2031, 2, 28), -7, mercado);
        gastar(MARCO, -3_000, mercado);
        gastar(LocalDate.of(2031, 3, 31), -5_000, mercado);
        gastar(DIA, 4_000, mercado);
        gastar(DIA, -9_000, null);
        gastar(LocalDate.of(2031, 4, 1), -7, mercado);

        assertThat(corpo(pedir(GET, ORCAMENTOS + "?mes=2031-03", null))).isEqualTo("["
                + "{\"id\":" + doLazer + ",\"mes\":\"2031-03\",\"categoria\":{\"id\":" + lazer
                + ",\"nome\":\"Lazer\"},\"limiteCentavos\":5000,\"gastoCentavos\":0,\"percentual\":0,"
                + "\"situacao\":\"OK\"},"
                + "{\"id\":" + doMercado + ",\"mes\":\"2031-03\",\"categoria\":{\"id\":" + mercado
                + ",\"nome\":\"Mercado\"},\"limiteCentavos\":10000,\"gastoCentavos\":8000,\"percentual\":80,"
                + "\"situacao\":\"ATENCAO\"}]");
    }

    @Test
    void deveCriarAlterarEExcluir() throws Exception {
        gastar(DIA, -600, mercado);

        MockHttpServletResponse criado = pedir(POST, ORCAMENTOS, orcamento("2031-03", mercado, 500));
        assertThat(criado.getStatus()).isEqualTo(201);
        assertThat(corpo(criado)).contains("\"gastoCentavos\":600,\"percentual\":120,\"situacao\":\"ESTOURADO\"");
        String rota = ORCAMENTOS + "/" + idDe(criado);

        MockHttpServletResponse alterado = pedir(PUT, rota, campos("limiteCentavos", 1_000));
        assertThat(alterado.getStatus()).isEqualTo(200);
        assertThat(corpo(alterado)).contains("\"mes\":\"2031-03\"", "\"limiteCentavos\":1000",
                "\"percentual\":60,\"situacao\":\"OK\"");
        assertThat(linha("orcamentos", idDe(criado))).containsEntry("limite_centavos", 1_000L);

        assertThat(pedir(DELETE, rota, null).getStatus()).isEqualTo(204);
        assertThat(pedir(DELETE, rota, null).getStatus()).isEqualTo(404);
    }

    @Test
    void deveRecusarCategoriaRepetidaNoMes() throws Exception {
        novoOrcamento(ana, mercado, MARCO, 1);

        MockHttpServletResponse repetido = pedir(POST, ORCAMENTOS, orcamento("2031-03", mercado, 2));

        assertThat(repetido.getStatus()).isEqualTo(409);
        assertThat(corpo(repetido)).contains("Esta categoria já tem um orçamento neste mês.");
        assertThat(pedir(POST, ORCAMENTOS, orcamento("2031-04", mercado, 2)).getStatus()).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?mes=", "?mes=2031-13", "?mes=2031-3", "?mes=2031-03-01", "?mes=1899-12",
            "?mes=3000-01"})
    void deveRecusarMesInvalidoNaUrl(String parametros) throws Exception {
        for (String rota : List.of(ORCAMENTOS, RELATORIOS + "/resumo", RELATORIOS + "/gastos-por-categoria",
                RELATORIOS + "/evolucao", RELATORIOS + "/maiores-estabelecimentos")) {
            recusou(pedir(GET, rota + parametros, null), "mes");
        }
    }

    @Test
    void deveRecusarCorpoInvalido() throws Exception {
        for (Object mes : new Object[] {null, "", 203103, List.of(2031, 3), "2031-13", "2031-03-01", "1899-12",
                "3000-01"}) {
            recusou(pedir(POST, ORCAMENTOS, orcamento(mes, mercado, 1)), "mes");
            recusou(pedir(POST, ORCAMENTOS + "/copiar", campos("mes", mes)), "mes");
        }
        recusou(pedir(POST, ORCAMENTOS, orcamento("2031-03", null, 1)), "categoriaId");
        long id = novoOrcamento(ana, mercado, MARCO, 1);
        for (Object limite : new Object[] {null, 0, -1, 10.5, 1_000_000_000_001L}) {
            recusou(pedir(POST, ORCAMENTOS, orcamento("2031-03", lazer, limite)), "limiteCentavos");
            recusou(pedir(PUT, ORCAMENTOS + "/" + id, campos("limiteCentavos", limite)), "limiteCentavos");
        }
        assertThat(contar("orcamentos")).isEqualTo(1);
    }

    @Test
    void deveCopiarSoAsCategoriasQueFaltam() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);
        novoOrcamento(ana, lazer, FEVEREIRO, 200);
        novoOrcamento(ana, lazer, MARCO, 999);
        novoOrcamento(bia, novaCategoria(bia, "Mercado"), FEVEREIRO, 300);

        assertThat(corpo(copiar())).isEqualTo("{\"copiados\":1}");
        assertThat(corpo(copiar())).isEqualTo("{\"copiados\":0}");

        assertThat(limitesDeMarco()).containsExactlyInAnyOrder(100L, 999L);
    }

    @Test
    void deveApagarOsOrcamentosComACategoria() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);
        novoOrcamento(ana, mercado, MARCO, 100);
        long outro = novoOrcamento(ana, lazer, MARCO, 100);

        assertThat(pedir(DELETE, CATEGORIAS + "/" + mercado, null).getStatus()).isEqualTo(204);

        assertThat(jdbc.queryForList("select id from orcamentos", Long.class)).containsExactly(outro);
    }

    @Test
    void deveDevolver404AoCriarComCategoriaQueAcabouDeSerExcluida() throws Exception {
        MockHttpServletResponse criacao = disputar(() -> categorias.excluir(mercado, ana.getId()),
                () -> pedir(POST, ORCAMENTOS, orcamento("2031-03", mercado, 1)));

        assertThat(criacao.getStatus()).isEqualTo(404);
        assertThat(contar("orcamentos")).isZero();
    }

    @Test
    void deveApagarOrcamentoCriadoEnquantoACategoriaEraExcluida() throws Exception {
        MockHttpServletResponse exclusao = disputar(
                () -> orcamentos.criar(new OrcamentoRequest(MES, mercado, 1L), ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        assertThat(contar("orcamentos")).isZero();
    }

    @Test
    void deveDevolver409NaSegundaDeDuasCriacoesIguais() throws Exception {
        MockHttpServletResponse segunda = disputar(
                () -> orcamentos.criar(new OrcamentoRequest(MES, mercado, 1L), ana.getId()),
                () -> pedir(POST, ORCAMENTOS, orcamento("2031-03", mercado, 2)));

        assertThat(segunda.getStatus()).isEqualTo(409);
        assertThat(limitesDeMarco()).containsExactly(1L);
    }

    @Test
    void deveCopiarORestoQuandoUmaCategoriaAcabouDeSerExcluida() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);
        novoOrcamento(ana, lazer, FEVEREIRO, 200);

        MockHttpServletResponse copia = disputar(() -> categorias.excluir(mercado, ana.getId()), this::copiar);

        assertThat(copia.getStatus()).isEqualTo(200);
        assertThat(limitesDeMarco()).containsExactly(200L);
    }

    @Test
    void naoDeveDuplicarEmCopiasSimultaneas() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);
        novoOrcamento(ana, lazer, FEVEREIRO, 200);

        MockHttpServletResponse segunda = disputar(() -> orcamentos.copiar(MES, ana.getId()), this::copiar);
        assertThat(corpo(segunda)).isEqualTo("{\"copiados\":0}");
        assertThat(limitesDeMarco()).containsExactlyInAnyOrder(100L, 200L);

        jdbc.update("delete from orcamentos where mes = ?", MARCO);
        assertThat(statusEmParalelo(8, () -> copiar().getStatus())).containsOnly(200);
        assertThat(limitesDeMarco()).containsExactlyInAnyOrder(100L, 200L);
    }

    /** A reaplicação dura até 10 s: usar o mesmo bloqueio de categorias dela faria a cópia desistir com 409. */
    @Test
    void deveCriarECopiarDuranteAReaplicacaoDeRegras() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);

        assertThat(responderDurante(() -> regras.reaplicar(ana.getId()), this::copiar).getStatus()).isEqualTo(200);
        assertThat(responderDurante(() -> regras.reaplicar(ana.getId()),
                () -> pedir(POST, ORCAMENTOS, orcamento("2031-03", lazer, 1))).getStatus()).isEqualTo(201);
    }

    private void gastar(LocalDate data, long valor, Long categoria) {
        novaTransacao(ana, conta, data, "Compra", valor, categoria, false);
    }

    private MockHttpServletResponse copiar() throws Exception {
        return pedir(POST, ORCAMENTOS + "/copiar", campos("mes", "2031-03"));
    }

    private List<Long> limitesDeMarco() {
        return jdbc.queryForList("select limite_centavos from orcamentos where usuario_id = ? and mes = ?", Long.class,
                ana.getId(), MARCO);
    }

    private static Map<String, Object> orcamento(Object mes, Long categoria, Object limite) {
        return campos("mes", mes, "categoriaId", categoria, "limiteCentavos", limite);
    }

    private MockHttpServletResponse pedir(HttpMethod metodo, String rota, Map<String, Object> corpo) throws Exception {
        return executar(corpo == null
                ? requisicao(metodo, rota, tokenAna) : requisicao(metodo, rota, tokenAna, corpo));
    }

    private static void recusou(MockHttpServletResponse resposta, String campo) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(400);
        assertThat(JsonPath.<List<String>>read(corpo(resposta), "$.erros[*].campo")).containsExactly(campo);
    }
}
