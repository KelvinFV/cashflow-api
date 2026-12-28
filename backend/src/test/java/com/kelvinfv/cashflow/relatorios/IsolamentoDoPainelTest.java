package com.kelvinfv.cashflow.relatorios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Ana e Bia com categorias, descrições e meses iguais, e a Ana com um histórico mais longo. Os 404 de cada rota com
 * id alheio estão em IsolamentoTest; aqui se conferem os totais e as escritas.
 */
class IsolamentoDoPainelTest extends TesteDoPainel {

    private static final LocalDate MARCO = LocalDate.of(2031, 3, 1);

    private long mercadoDaBia;
    private long orcamentoDaBia;
    private long metaDaBia;

    @BeforeEach
    void criarDadosIguais() {
        for (String data : List.of("2030-12-10", "2031-01-10", "2031-02-10", "2031-03-10")) {
            lancar(data, "Feira", -9_000, mercado);
            lancar(data, "Feira", 70_000, null);
            lancar(data, "Feira", -500, null);
        }
        novoOrcamento(ana, mercado, MARCO, 10_000);
        novoOrcamento(ana, lazer, MARCO, 10_000);
        novaMeta(ana, "Viagem", 100, 100, DIA);

        long contaDaBia = novaConta(bia, "Banco");
        mercadoDaBia = novaCategoria(bia, "Mercado");
        novaTransacao(bia, contaDaBia, LocalDate.of(2031, 2, 28), "Feira", -40, mercadoDaBia, false);
        novaTransacao(bia, contaDaBia, DIA, "feira", -30, mercadoDaBia, false);
        novaTransacao(bia, contaDaBia, DIA.minusDays(1), "Salário", 100, null, false);
        orcamentoDaBia = novoOrcamento(bia, mercadoDaBia, MARCO, 60);
        metaDaBia = novaMeta(bia, "Viagem", 100, 10, DIA);
    }

    @Test
    void deveSomarSoOsPropriosDadosEmTodasAsRotas() throws Exception {
        String categoria = "{\"id\":" + mercadoDaBia + ",\"nome\":\"Mercado\"}";
        assertThat(lerDaBia(RELATORIOS + "/resumo?mes=2031-03")).isEqualTo("{\"mes\":\"2031-03\","
                + "\"receitasCentavos\":100,\"despesasCentavos\":30,\"saldoCentavos\":70,"
                + "\"mediaDespesasCentavos\":40,\"mesesNaMedia\":1,\"variacaoPercentual\":-25}");
        assertThat(lerDaBia(RELATORIOS + "/gastos-por-categoria?mes=2031-03")).isEqualTo("{\"mes\":\"2031-03\","
                + "\"totalCentavos\":30,\"categorias\":[{\"categoria\":" + categoria
                + ",\"totalCentavos\":30,\"mediaCentavos\":40}]}");
        assertThat(lerDaBia(RELATORIOS + "/maiores-estabelecimentos?mes=2031-03")).isEqualTo("{\"mes\":\"2031-03\","
                + "\"estabelecimentos\":[{\"descricao\":\"feira\",\"totalCentavos\":30,\"quantidade\":1}]}");
        String evolucao = lerDaBia(RELATORIOS + "/evolucao?mes=2031-03");
        assertThat(JsonPath.<List<Integer>>read(evolucao, "$.meses[*].despesasCentavos"))
                .containsExactly(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 40, 30);
        assertThat(JsonPath.<List<Integer>>read(evolucao, "$.meses[*].receitasCentavos"))
                .containsExactly(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 100);
        assertThat(lerDaBia(ORCAMENTOS + "?mes=2031-03")).isEqualTo("[{\"id\":" + orcamentoDaBia
                + ",\"mes\":\"2031-03\",\"categoria\":" + categoria + ",\"limiteCentavos\":60,\"gastoCentavos\":30,"
                + "\"percentual\":50,\"situacao\":\"OK\"}]");
        assertThat(JsonPath.<List<Integer>>read(lerDaBia(METAS), "$[*].id")).containsExactly((int) metaDaBia);
    }

    @Test
    void deveEscreverSoNosPropriosDadosMesmoComODonoNoCorpo() throws Exception {
        List<String> daAna = linhasDaAna();
        long idDaAna = ana.getId();

        assertThat(daBia(POST, ORCAMENTOS + "/copiar", campos("mes", "2031-04", "usuarioId", idDaAna)))
                .isEqualTo("{\"copiados\":1}");
        daBia(POST, ORCAMENTOS, campos("mes", "2031-05", "categoriaId", mercadoDaBia, "limiteCentavos", 1,
                "usuarioId", idDaAna));
        daBia(PUT, ORCAMENTOS + "/" + orcamentoDaBia, campos("limiteCentavos", 2, "usuarioId", idDaAna));
        Map<String, Object> meta = campos("nome", "Nova", "valorAlvoCentavos", 5, "valorGuardadoCentavos", 0,
                "prazo", "2031-06-30", "usuarioId", idDaAna);
        daBia(POST, METAS, meta);
        daBia(PUT, METAS + "/" + metaDaBia, meta);

        assertThat(linhasDaAna()).isEqualTo(daAna);
        assertThat(jdbc.queryForObject("select count(*) from orcamentos where usuario_id = ?", Long.class,
                bia.getId())).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from metas where usuario_id = ? and nome = 'Nova'",
                Long.class, bia.getId())).isEqualTo(2);

        daBia(DELETE, ORCAMENTOS + "/" + orcamentoDaBia, null);
        daBia(DELETE, METAS + "/" + metaDaBia, null);
        daBia(DELETE, CATEGORIAS + "/" + mercadoDaBia, null);
        assertThat(linhasDaAna()).isEqualTo(daAna);
    }

    private String lerDaBia(String rota) throws Exception {
        return daBia(GET, rota, null);
    }

    private String daBia(HttpMethod metodo, String rota, Map<String, Object> corpo) throws Exception {
        MockHttpServletResponse resposta = executar(corpo == null
                ? requisicao(metodo, rota, tokenBia) : requisicao(metodo, rota, tokenBia, corpo));
        assertThat(resposta.getStatus()).as("%s %s %s", metodo, rota, corpo(resposta)).isBetween(200, 204);
        return corpo(resposta);
    }

    private List<String> linhasDaAna() {
        return fotografiaDoBanco().stream()
                .filter(linha -> linha.contains("\"usuario_id\": " + ana.getId() + ",")).toList();
    }
}
