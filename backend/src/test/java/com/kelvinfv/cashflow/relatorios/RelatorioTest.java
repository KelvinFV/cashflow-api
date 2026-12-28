package com.kelvinfv.cashflow.relatorios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

class RelatorioTest extends TesteComTransacoes {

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
    void deveResumirOMesSemHistorico() throws Exception {
        assertThat(ler("/resumo?mes=2031-03")).isEqualTo("{\"mes\":\"2031-03\",\"receitasCentavos\":0,"
                + "\"despesasCentavos\":0,\"saldoCentavos\":0,\"mediaDespesasCentavos\":null,\"mesesNaMedia\":0,"
                + "\"variacaoPercentual\":null}");
        lancar("2031-03-01", 500, null);
        lancar("2031-03-31", -800, mercado);
        lancar("2031-04-01", -7, mercado);
        assertThat(ler("/resumo?mes=2031-03")).isEqualTo("{\"mes\":\"2031-03\",\"receitasCentavos\":500,"
                + "\"despesasCentavos\":800,\"saldoCentavos\":-300,\"mediaDespesasCentavos\":null,\"mesesNaMedia\":0,"
                + "\"variacaoPercentual\":null}");
    }

    /** O histórico começa em janeiro, com uma receita: dezembro fica fora, e fevereiro, vazio, conta como zero. */
    @Test
    void deveCalcularAMediaSoComOsMesesDepoisDaPrimeiraTransacao() throws Exception {
        lancar("2031-01-31", 100, null);
        lancar("2031-01-31", -201, mercado);
        lancar("2031-03-05", -150, mercado);

        assertThat(ler("/resumo?mes=2031-03")).contains(
                "\"mediaDespesasCentavos\":101,\"mesesNaMedia\":2,\"variacaoPercentual\":49}");
        assertThat(ler("/resumo?mes=2031-04")).contains(
                "\"mediaDespesasCentavos\":117,\"mesesNaMedia\":3,\"variacaoPercentual\":-100}");
        // Janeiro saiu da janela.
        assertThat(ler("/resumo?mes=2031-05")).contains("\"mediaDespesasCentavos\":50,\"mesesNaMedia\":3");
        assertThat(ler("/resumo?mes=2031-12")).contains(
                "\"mediaDespesasCentavos\":0,\"mesesNaMedia\":3,\"variacaoPercentual\":null}");
    }

    @Test
    void deveSomarOsGastosPorCategoria() throws Exception {
        long moradia = novaCategoria(ana, "Moradia");
        lancar("2031-02-10", -100, mercado);
        lancar("2031-02-10", -900, moradia);
        lancar("2031-03-01", -300, mercado);
        lancar("2031-03-31", -400, mercado);
        lancar("2031-03-10", 650, mercado);
        lancar("2031-03-10", -50, lazer);
        lancar("2031-03-10", -800, null);

        assertThat(ler("/gastos-por-categoria?mes=2031-03")).isEqualTo("{\"mes\":\"2031-03\",\"totalCentavos\":1550,"
                + "\"categorias\":[{\"categoria\":null,\"totalCentavos\":800,\"mediaCentavos\":0},"
                + "{\"categoria\":{\"id\":" + mercado + ",\"nome\":\"Mercado\"},\"totalCentavos\":700,"
                + "\"mediaCentavos\":100},"
                + "{\"categoria\":{\"id\":" + lazer + ",\"nome\":\"Lazer\"},\"totalCentavos\":50,"
                + "\"mediaCentavos\":0}]}");
        assertThat(ler("/gastos-por-categoria?mes=2031-02")).contains("\"totalCentavos\":900,\"mediaCentavos\":null");
        assertThat(ler("/gastos-por-categoria?mes=2031-04")).endsWith("\"totalCentavos\":0,\"categorias\":[]}");
    }

    @Test
    void deveDevolverDozeMesesComZeroNosVazios() throws Exception {
        lancar("2030-03-31", -7, null);
        lancar("2030-04-01", -10, null);
        lancar("2031-03-31", 30, null);
        lancar("2031-03-01", -40, null);
        lancar("2031-04-01", -7, null);

        String corpo = ler("/evolucao?mes=2031-03");

        assertThat(JsonPath.<List<String>>read(corpo, "$.meses[*].mes")).containsExactly("2030-04", "2030-05",
                "2030-06", "2030-07", "2030-08", "2030-09", "2030-10", "2030-11", "2030-12", "2031-01", "2031-02",
                "2031-03");
        assertThat(corpo).contains(
                "{\"mes\":\"2030-04\",\"receitasCentavos\":0,\"despesasCentavos\":10,\"saldoCentavos\":-10}",
                "{\"mes\":\"2030-05\",\"receitasCentavos\":0,\"despesasCentavos\":0,\"saldoCentavos\":0}",
                "{\"mes\":\"2031-03\",\"receitasCentavos\":30,\"despesasCentavos\":40,\"saldoCentavos\":-10}");
    }

    @Test
    void deveFuncionarNosLimitesDaFaixa() throws Exception {
        lancar("1900-01-01", -10, null);
        lancar("2999-12-31", -20, null);

        assertThat(JsonPath.<List<String>>read(ler("/evolucao?mes=1900-02"), "$.meses[*].mes"))
                .containsExactly("1900-01", "1900-02");
        assertThat(ler("/evolucao?mes=1900-01")).contains("\"despesasCentavos\":10");
        assertThat(ler("/evolucao?mes=2999-12")).contains("\"despesasCentavos\":20");
        assertThat(ler("/resumo?mes=1900-01")).contains("\"despesasCentavos\":10", "\"mesesNaMedia\":0");
        assertThat(ler("/resumo?mes=2999-12")).contains("\"despesasCentavos\":20", "\"mesesNaMedia\":3");
    }

    @Test
    void deveAgruparEstabelecimentosComAEscritaMaisRecente() throws Exception {
        lancar("2031-03-20", "PADARIA PÃO", -100);
        lancar("2031-03-21", "Padaria Pão", -150);
        lancar("2031-03-02", "padaria  pao", -50);
        lancar("2031-03-05", "Aluguel", -900);
        lancar("2031-03-05", "Aluguel", 5_000);
        lancar("2031-02-28", "Padaria Pão", -9_999);

        assertThat(ler("/maiores-estabelecimentos?mes=2031-03")).isEqualTo("{\"mes\":\"2031-03\",\"estabelecimentos\":["
                + "{\"descricao\":\"Aluguel\",\"totalCentavos\":900,\"quantidade\":1},"
                + "{\"descricao\":\"Padaria Pão\",\"totalCentavos\":300,\"quantidade\":3}]}");
        assertThat(ler("/maiores-estabelecimentos?mes=2031-03&limite=1")).doesNotContain("Padaria");
    }

    @Test
    void deveLimitarOsEstabelecimentos() throws Exception {
        for (int i = 0; i < 21; i++) {
            lancar("2031-03-10", "Loja " + i, -1 - i);
        }
        assertThat(quantidadeCom("")).isEqualTo(5);
        assertThat(quantidadeCom("&limite=20")).isEqualTo(20);
        for (String limite : List.of("0", "21", "-1", "abc", "1.5")) {
            MockHttpServletResponse resposta = executar(requisicao(GET,
                    RELATORIOS + "/maiores-estabelecimentos?mes=2031-03&limite=" + limite, tokenAna));
            assertThat(resposta.getStatus()).as(limite).isEqualTo(400);
            assertThat(JsonPath.<List<String>>read(corpo(resposta), "$.erros[*].campo")).containsExactly("limite");
        }
    }

    /** Um double não representaria este total: ele passa de 2^53 e termina em 1. */
    @Test
    void deveSomarValoresGrandesSemPerderCentavos() throws Exception {
        jdbc.update("insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, "
                + "descricao_original, descricao_original_normalizada, valor_centavos, categoria_manual, criado_em) "
                + "select ?, ?, date '2031-03-10', 'A', 'A', 'A', 'A', -1000000000000, false, now() "
                + "from generate_series(1, 10000)", ana.getId(), conta);
        lancar("2031-03-10", "A", -1);

        for (String relatorio : List.of("/resumo", "/gastos-por-categoria", "/evolucao", "/maiores-estabelecimentos")) {
            assertThat(ler(relatorio + "?mes=2031-03")).as(relatorio).contains(":10000000000000001");
        }
    }

    private int quantidadeCom(String parametro) throws Exception {
        return JsonPath.<List<Object>>read(ler("/maiores-estabelecimentos?mes=2031-03" + parametro),
                "$.estabelecimentos").size();
    }

    private void lancar(String data, long valor, Long categoria) {
        novaTransacao(ana, conta, LocalDate.parse(data), "Lançamento", valor, categoria, false);
    }

    private void lancar(String data, String descricao, long valor) {
        novaTransacao(ana, conta, LocalDate.parse(data), descricao, valor, null, false);
    }

    private String ler(String rota) throws Exception {
        MockHttpServletResponse resposta = executar(requisicao(GET, RELATORIOS + rota, tokenAna));
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(200);
        return corpo(resposta);
    }
}
