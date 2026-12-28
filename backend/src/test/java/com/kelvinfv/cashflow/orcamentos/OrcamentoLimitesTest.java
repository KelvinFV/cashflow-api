package com.kelvinfv.cashflow.orcamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import jakarta.persistence.EntityManagerFactory;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;

/** Limites, validação e cópia dos orçamentos pela API. */
class OrcamentoLimitesTest extends TesteDoPainel {

    private static final LocalDate FEVEREIRO = LocalDate.of(2031, 2, 1);
    private static final LocalDate MARCO = LocalDate.of(2031, 3, 1);
    private static final long MAXIMO = 1_000_000_000_000L;

    @Autowired
    private EntityManagerFactory fabrica;

    /** O gasto vem de duas transações, e a mesma classificação sai ao criar, listar e alterar. */
    @ParameterizedTest
    @CsvSource({
            "7999, 10000, 79, OK",
            "8000, 10000, 80, ATENCAO",
            "9999, 10000, 99, ATENCAO",
            "10000, 10000, 100, ESTOURADO",
            "10001, 10000, 100, ESTOURADO",
            "25099, 10000, 250, ESTOURADO",
            "2, 1, 200, ESTOURADO",
            "2, 1000000000000, 0, OK",
            "799999999999, 1000000000000, 79, OK",
            "800000000000, 1000000000000, 80, ATENCAO",
            "999999999999, 1000000000000, 99, ATENCAO",
            "1000000000000, 1000000000000, 100, ESTOURADO"})
    void deveClassificarIgualAoCriarListarEAlterar(long gasto, long limite, long percentual, String situacao)
            throws Exception {
        lancar("2031-03-01", -1, mercado);
        lancar("2031-03-31", 1 - gasto, mercado);
        String esperado = "\"limiteCentavos\":" + limite + ",\"gastoCentavos\":" + gasto + ",\"percentual\":"
                + percentual + ",\"situacao\":\"" + situacao + "\"}";

        MockHttpServletResponse criado = pedir(POST, ORCAMENTOS, orcamento("2031-03", mercado, limite));
        assertThat(criado.getStatus()).isEqualTo(201);
        assertThat(corpo(criado)).endsWith(esperado);
        assertThat(ler(ORCAMENTOS + "?mes=2031-03")).endsWith(esperado + "]");

        String rota = ORCAMENTOS + "/" + idDe(criado);
        assertThat(pedir(PUT, rota, campos("limiteCentavos", limite == 1 ? 2 : 1)).getStatus()).isEqualTo(200);
        assertThat(corpo(pedir(PUT, rota, campos("limiteCentavos", limite)))).endsWith(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"99999999999999999999", "-99999999999999999999", "1e3", "1.0", "\"abc\"", "true", "[]",
            "{}", "1000000000001", "0", "null"})
    void deveRecusarLimiteQueNaoSejaUmInteiroNaFaixa(String limite) throws Exception {
        long id = novoOrcamento(ana, mercado, MARCO, 5);
        List<String> antes = fotografiaDoBanco();

        recusou(pedirTexto(POST, ORCAMENTOS,
                "{\"mes\":\"2031-03\",\"categoriaId\":" + lazer + ",\"limiteCentavos\":" + limite + "}"),
                "limiteCentavos");
        recusou(pedirTexto(PUT, ORCAMENTOS + "/" + id, "{\"limiteCentavos\":" + limite + "}"), "limiteCentavos");

        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    @Test
    void deveApontarTodosOsCamposQueFaltam() throws Exception {
        recusou(pedir(POST, ORCAMENTOS, campos()), "categoriaId", "limiteCentavos", "mes");
        recusou(pedir(POST, ORCAMENTOS + "/copiar", campos()), "mes");
        recusou(pedirTexto(POST, ORCAMENTOS, "{\"mes\":\"2031-03\",\"categoriaId\":\"abc\",\"limiteCentavos\":1}"),
                "categoriaId");
        for (String corpo : List.of("", "{", "null")) {
            assertThat(pedirTexto(POST, ORCAMENTOS, corpo).getStatus()).as(corpo).isEqualTo(400);
            assertThat(pedirTexto(POST, ORCAMENTOS + "/copiar", corpo).getStatus()).as(corpo).isEqualTo(400);
        }
        assertThat(contar("orcamentos")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2031-00", "abc", "31-03", "-2031-03", "%2B12031-03", "2031/03", "2031-03T00",
            "9999999999-01", "0000-01"})
    void deveRecusarMesMalEscritoNaUrl(String mes) throws Exception {
        for (String rota : List.of(ORCAMENTOS, RELATORIOS + "/resumo", RELATORIOS + "/gastos-por-categoria",
                RELATORIOS + "/evolucao", RELATORIOS + "/maiores-estabelecimentos")) {
            // Como URI pronta, para o %2B chegar como "+" em vez de ser codificado de novo.
            MockHttpServletResponse resposta = executar(get(URI.create(rota + "?mes=" + mes))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAna));
            recusou(resposta, "mes");
        }
    }

    @Test
    void deveRecusarIdQueNaoSejaNumero() throws Exception {
        for (String id : List.of("abc", "99999999999999999999", "1.5", "copiar")) {
            assertThat(pedir(PUT, ORCAMENTOS + "/" + id, campos("limiteCentavos", 1)).getStatus()).isEqualTo(400);
            assertThat(pedir(DELETE, ORCAMENTOS + "/" + id, null).getStatus()).isEqualTo(400);
            assertThat(pedir(GET, METAS + "/" + id, null).getStatus()).isEqualTo(400);
        }
    }

    /** Mês, categoria e id enviados na edição são ignorados: só o limite muda. */
    @Test
    void deveAlterarSoOLimite() throws Exception {
        long id = novoOrcamento(ana, mercado, MARCO, 5);
        Map<String, Object> antes = linha("orcamentos", id);

        assertThat(pedir(PUT, ORCAMENTOS + "/" + id, campos("limiteCentavos", 7, "mes", "2031-09", "categoriaId",
                lazer, "id", 1)).getStatus()).isEqualTo(200);

        antes.put("limite_centavos", 7L);
        assertThat(linha("orcamentos", id)).isEqualTo(antes);
    }

    @Test
    void deveCriarUmSoComOitoPedidosIguaisAoMesmoTempo() throws Exception {
        List<Integer> status = statusEmParalelo(8,
                () -> pedir(POST, ORCAMENTOS, orcamento("2031-03", mercado, 1)).getStatus());

        assertThat(status).containsExactly(201, 409, 409, 409, 409, 409, 409, 409);
        assertThat(contar("orcamentos")).isEqualTo(1);
    }

    @Test
    void deveCopiarDeDezembroParaJaneiroSoOMesAnterior() throws Exception {
        long origem = novoOrcamento(ana, mercado, LocalDate.of(2031, 12, 1), 100);
        novoOrcamento(ana, lazer, LocalDate.of(2031, 11, 1), 200);
        novoOrcamento(ana, lazer, LocalDate.of(2031, 1, 1), 300);
        Map<String, Object> antes = linha("orcamentos", origem);
        lancar("2031-12-31", -99, mercado);
        lancar("2032-01-01", -80, mercado);

        copiou(copiarPara("2032-01"), 1);

        assertThat(ler(ORCAMENTOS + "?mes=2032-01")).contains("\"nome\":\"Mercado\"").endsWith(
                "\"limiteCentavos\":100,\"gastoCentavos\":80,\"percentual\":80,\"situacao\":\"ATENCAO\"}]");
        assertThat(linha("orcamentos", origem)).isEqualTo(antes);
        assertThat(contar("orcamentos")).isEqualTo(4);
    }

    @Test
    void deveRepetirACopiaSemDesfazerOQueMudouNoMes() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);
        novoOrcamento(ana, lazer, FEVEREIRO, 200);
        copiou(copiarPara("2031-03"), 2);
        List<Integer> ids = JsonPath.read(ler(ORCAMENTOS + "?mes=2031-03"), "$[*].id");
        pedir(PUT, ORCAMENTOS + "/" + ids.get(0), campos("limiteCentavos", 555));

        List<String> antes = fotografiaDoBanco();
        copiou(copiarPara("2031-03"), 0);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);

        // O que o usuário apagou volta: para a cópia, a categoria está sem orçamento.
        pedir(DELETE, ORCAMENTOS + "/" + ids.get(1), null);
        copiou(copiarPara("2031-03"), 1);
        assertThat(JsonPath.<List<Integer>>read(ler(ORCAMENTOS + "?mes=2031-03"), "$[*].limiteCentavos"))
                .containsExactly(555, 100);
    }

    @Test
    void deveCopiarNosExtremosDaFaixa() throws Exception {
        novoOrcamento(ana, mercado, LocalDate.of(1900, 1, 1), 1);
        novoOrcamento(ana, mercado, LocalDate.of(2999, 11, 1), MAXIMO);

        copiou(copiarPara("1900-01"), 0);
        copiou(copiarPara("1900-02"), 1);
        copiou(copiarPara("2999-12"), 1);
        assertThat(ler(ORCAMENTOS + "?mes=2999-12")).contains("\"mes\":\"2999-12\"", "\"limiteCentavos\":" + MAXIMO);
    }

    @Test
    void naoDeveCopiarNemHerdarOrcamentosDeCategoriaApagada() throws Exception {
        novoOrcamento(ana, mercado, FEVEREIRO, 100);
        novoOrcamento(ana, lazer, FEVEREIRO, 200);
        assertThat(pedir(DELETE, CATEGORIAS + "/" + mercado, null).getStatus()).isEqualTo(204);
        assertThat(pedir(POST, CATEGORIAS, campos("nome", "Mercado")).getStatus()).isEqualTo(201);

        copiou(copiarPara("2031-03"), 1);

        assertThat(JsonPath.<List<String>>read(ler(ORCAMENTOS + "?mes=2031-03"), "$[*].categoria.nome"))
                .containsExactly("Lazer");
        problema(pedir(POST, ORCAMENTOS, orcamento("2031-03", mercado, 1)), 404, "Categoria não encontrada.");
    }

    @Test
    void deveListarComDuasConsultasNaoImportaQuantosExistam() throws Exception {
        novoOrcamento(ana, mercado, MARCO, 100);
        assertThat(consultasDaListagem(1)).isEqualTo(2);

        for (int i = 0; i < 30; i++) {
            long categoria = novaCategoria(ana, "Categoria " + i);
            novoOrcamento(ana, categoria, MARCO, 100);
            lancar("2031-03-10", -10, categoria);
        }
        assertThat(consultasDaListagem(31)).isEqualTo(2);
    }

    private long consultasDaListagem(int esperados) throws Exception {
        Statistics estatisticas = fabrica.unwrap(SessionFactory.class).getStatistics();
        boolean antes = estatisticas.isStatisticsEnabled();
        estatisticas.setStatisticsEnabled(true);
        estatisticas.clear();
        try {
            assertThat(JsonPath.<List<Object>>read(ler(ORCAMENTOS + "?mes=2031-03"), "$")).hasSize(esperados);
            return estatisticas.getPrepareStatementCount();
        } finally {
            estatisticas.setStatisticsEnabled(antes);
        }
    }

    private static Map<String, Object> orcamento(String mes, Long categoria, long limite) {
        return campos("mes", mes, "categoriaId", categoria, "limiteCentavos", limite);
    }
}
