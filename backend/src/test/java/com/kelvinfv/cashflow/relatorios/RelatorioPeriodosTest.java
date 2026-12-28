package com.kelvinfv.cashflow.relatorios;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Que dias e que meses entram em cada conta. Os valores esperados foram somados à mão. */
class RelatorioPeriodosTest extends TesteDoPainel {

    @ParameterizedTest
    @CsvSource({
            "2031-04, 2031-03-31, 2031-04-01, 2031-04-30, 2031-05-01",
            "2031-01, 2030-12-31, 2031-01-01, 2031-01-31, 2031-02-01",
            "2031-12, 2031-11-30, 2031-12-01, 2031-12-31, 2032-01-01",
            "2031-02, 2031-01-31, 2031-02-01, 2031-02-28, 2031-03-01",
            "2032-02, 2032-01-31, 2032-02-01, 2032-02-29, 2032-03-01",
            "2032-03, 2032-02-29, 2032-03-01, 2032-03-31, 2032-04-01",
            "2100-02, 2100-01-31, 2100-02-01, 2100-02-28, 2100-03-01"})
    void deveContarOPrimeiroEOUltimoDiaENaoOsVizinhos(YearMonth mes, String vespera, String primeiro, String ultimo,
            String seguinte) throws Exception {
        lancar(vespera, -1_000, mercado);
        lancar(vespera, 7_777, mercado);
        lancar(primeiro, -30, mercado);
        lancar(primeiro, 200, mercado);
        lancar(ultimo, -4, mercado);
        lancar(ultimo, 9, mercado);
        lancar(seguinte, -5_000, mercado);
        lancar(seguinte, 8_888, mercado);
        novoOrcamento(ana, mercado, mes.atDay(1), 100);

        // (34 - 1000) / 1000 = -96,6%
        resumo(mes.toString(), 209, 34, 175, 1_000L, 1, -97L);
        assertThat(ler(RELATORIOS + "/gastos-por-categoria?mes=" + mes)).isEqualTo("{\"mes\":\"" + mes
                + "\",\"totalCentavos\":34,\"categorias\":[{\"categoria\":{\"id\":" + mercado
                + ",\"nome\":\"Mercado\"},\"totalCentavos\":34,\"mediaCentavos\":1000}]}");
        assertThat(ler(RELATORIOS + "/evolucao?mes=" + mes)).endsWith(",{\"mes\":\"" + mes.minusMonths(1)
                + "\",\"receitasCentavos\":7777,\"despesasCentavos\":1000,\"saldoCentavos\":6777},{\"mes\":\"" + mes
                + "\",\"receitasCentavos\":209,\"despesasCentavos\":34,\"saldoCentavos\":175}]}");
        assertThat(ler(RELATORIOS + "/maiores-estabelecimentos?mes=" + mes)).endsWith(
                "[{\"descricao\":\"Lançamento\",\"totalCentavos\":34,\"quantidade\":2}]}");
        assertThat(ler(ORCAMENTOS + "?mes=" + mes)).contains("\"gastoCentavos\":34,");
    }

    /** Uma receita de um centavo já marca o início do histórico, sem mudar a soma das despesas. */
    @ParameterizedTest
    @CsvSource({"2031-07-01, 0", "2031-06-30, 0", "2031-06-01, 0", "2031-05-31, 1", "2031-05-01, 1", "2031-04-30, 2",
            "2031-04-01, 2", "2031-03-31, 3", "2031-03-01, 3", "2031-02-28, 3", "1900-01-01, 3"})
    void deveContarOsMesesDesdeAPrimeiraTransacao(String primeira, int meses) throws Exception {
        lancar(primeira, 1, null);

        assertThat(ler(RELATORIOS + "/resumo?mes=2031-06")).endsWith("\"mediaDespesasCentavos\":"
                + (meses == 0 ? "null" : "0") + ",\"mesesNaMedia\":" + meses + ",\"variacaoPercentual\":null}");
    }

    /** Março 100, abril vazio, maio 201 e junho 150. */
    @Test
    void deveCalcularMediaEVariacaoComMesZeradoNoMeio() throws Exception {
        lancar("2031-03-31", -100, mercado);
        lancar("2031-05-01", -201, null);
        lancar("2031-06-15", -150, lazer);

        resumo("2031-02", 0, 0, 0, null, 0, null);
        resumo("2031-03", 0, 100, -100, null, 0, null);
        resumo("2031-04", 0, 0, 0, 100L, 1, -100L);
        resumo("2031-05", 0, 201, -201, 50L, 2, 302L);
        // 301 / 3 = 100,33 e 50 / 100.
        resumo("2031-06", 0, 150, -150, 100L, 3, 50L);
        // (0 + 201 + 150) / 3
        resumo("2031-07", 0, 0, 0, 117L, 3, -100L);
        resumo("2031-09", 0, 0, 0, 50L, 3, -100L);
        resumo("2031-10", 0, 0, 0, 0L, 3, null);
    }

    /** Novembro 300, dezembro 600, janeiro 900 e fevereiro (bissexto) 600, com reembolsos que não abatem nada. */
    @Test
    void deveAtravessarOAnoSemDescontarReembolsos() throws Exception {
        lancar("2031-10-31", -99_999, mercado);
        lancar("2031-11-01", -300, mercado);
        lancar("2031-12-31", -600, mercado);
        lancar("2031-12-31", 550, mercado);
        lancar("2032-01-01", -900, mercado);
        lancar("2032-02-29", -600, mercado);
        lancar("2032-02-29", 250, mercado);

        resumo("2032-02", 250, 600, -350, 600L, 3, 0L);
        lancar("2032-02-29", -600, mercado);
        resumo("2032-02", 250, 1_200, -950, 600L, 3, 100L);
    }

    @Test
    void deveManterAMediaDeCadaCategoriaNosMesmosMesesDoResumo() throws Exception {
        long moradia = novaCategoria(ana, "Moradia");
        lancar("2031-03-10", -100, mercado);
        lancar("2031-04-10", -999, moradia);
        lancar("2031-05-10", -200, mercado);
        lancar("2031-05-10", -31, null);
        lancar("2031-05-10", 5_000, lazer);
        lancar("2031-06-10", -90, lazer);
        lancar("2031-06-10", -50, mercado);
        lancar("2031-06-10", -10, null);
        lancar("2031-06-10", 700, moradia);

        // Mercado 300 / 3; sem categoria 31 / 3. Moradia só tem receita em junho e não aparece.
        assertThat(ler(RELATORIOS + "/gastos-por-categoria?mes=2031-06")).isEqualTo("{\"mes\":\"2031-06\","
                + "\"totalCentavos\":150,\"categorias\":["
                + "{\"categoria\":{\"id\":" + lazer + ",\"nome\":\"Lazer\"},\"totalCentavos\":90,\"mediaCentavos\":0},"
                + "{\"categoria\":{\"id\":" + mercado + ",\"nome\":\"Mercado\"},\"totalCentavos\":50,"
                + "\"mediaCentavos\":100},"
                + "{\"categoria\":null,\"totalCentavos\":10,\"mediaCentavos\":10}]}");
        // (100 + 999 + 231) / 3 = 443,33; (150 - 443) / 443 = -66,1%.
        resumo("2031-06", 700, 150, 550, 443L, 3, -66L);
    }

    @Test
    void deveDevolverOsDozeMesesZeradosParaQuemNaoTemTransacoes() throws Exception {
        String corpo = ler(RELATORIOS + "/evolucao?mes=2032-02");

        assertThat(JsonPath.<List<String>>read(corpo, "$.meses[*].mes")).containsExactly("2031-03", "2031-04",
                "2031-05", "2031-06", "2031-07", "2031-08", "2031-09", "2031-10", "2031-11", "2031-12", "2032-01",
                "2032-02");
        for (String campo : List.of("receitasCentavos", "despesasCentavos", "saldoCentavos")) {
            assertThat(JsonPath.<List<Integer>>read(corpo, "$.meses[*]." + campo)).hasSize(12).containsOnly(0);
        }
        assertThat(ler(RELATORIOS + "/maiores-estabelecimentos?mes=2032-02"))
                .isEqualTo("{\"mes\":\"2032-02\",\"estabelecimentos\":[]}");
        assertThat(ler(RELATORIOS + "/gastos-por-categoria?mes=2032-02"))
                .isEqualTo("{\"mes\":\"2032-02\",\"totalCentavos\":0,\"categorias\":[]}");
    }

    @ParameterizedTest
    @CsvSource({"1900-01, 1900-01, 1", "1900-02, 1900-01, 2", "1900-11, 1900-01, 11", "1900-12, 1900-01, 12",
            "1901-01, 1900-02, 12", "2999-12, 2999-01, 12"})
    void deveCortarAEvolucaoNoInicioDaFaixa(YearMonth mes, String primeiro, int quantidade) throws Exception {
        novaTransacao(ana, conta, mes.atEndOfMonth(), "Fim", -5, null, false);
        novaTransacao(ana, conta, LocalDate.of(1900, 1, 1), "Início", 3, null, false);

        String corpo = ler(RELATORIOS + "/evolucao?mes=" + mes);

        List<String> meses = JsonPath.read(corpo, "$.meses[*].mes");
        assertThat(meses).hasSize(quantidade).startsWith(primeiro).endsWith(mes.toString()).isSorted();
        assertThat(JsonPath.<List<Integer>>read(corpo, "$.meses[*].despesasCentavos")).endsWith(5);
        assertThat(JsonPath.<Integer>read(corpo, "$.meses[0].receitasCentavos"))
                .isEqualTo(primeiro.equals("1900-01") ? 3 : 0);
    }

    private void resumo(String mes, long receitas, long despesas, long saldo, Long media, int meses, Long variacao)
            throws Exception {
        assertThat(ler(RELATORIOS + "/resumo?mes=" + mes)).isEqualTo("{\"mes\":\"" + mes + "\",\"receitasCentavos\":"
                + receitas + ",\"despesasCentavos\":" + despesas + ",\"saldoCentavos\":" + saldo
                + ",\"mediaDespesasCentavos\":" + media + ",\"mesesNaMedia\":" + meses + ",\"variacaoPercentual\":"
                + variacao + "}");
    }
}
