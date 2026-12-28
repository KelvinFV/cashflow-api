package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** O que a API mostra é conferido com uma soma feita aqui, linha por linha, sem as consultas dos relatórios. */
class PainelDoVisitanteTest extends TesteDaDemo {

    private record Linha(LocalDate data, long valor, String categoria) {
    }

    /** O dia do visitante é o de São Paulo, três horas atrás de UTC. */
    @ParameterizedTest
    @CsvSource({
            "2031-04-01T02:59:59Z, 2031-03-31",
            "2031-04-01T03:00:00Z, 2031-04-01",
            "2032-01-01T02:59:59Z, 2031-12-31",
            "2032-01-01T03:00:00Z, 2032-01-01",
            "2032-02-29T15:00:00Z, 2032-02-29",
            "2032-03-01T01:00:00Z, 2032-02-29"})
    void deveMostrarNoPainelAsMesmasSomasDasTransacoes(String agora, LocalDate hoje) throws Exception {
        irPara(agora);
        Sessao visitante = novaSessao();
        List<Linha> linhas = linhasDe(visitante.id());
        YearMonth atual = YearMonth.from(hoje);

        assertThat(linhas).isNotEmpty().allMatch(linha -> !linha.data().isAfter(hoje));
        assertThat(linhas).as("algo aconteceu hoje ou neste mês").anyMatch(l -> YearMonth.from(l.data()).equals(atual));
        assertThat(JsonPath.<Integer>read(ler(TRANSACOES, visitante.token()), "$.totalItens"))
                .isEqualTo(linhas.size());

        List<Map<String, Object>> evolucao = JsonPath.read(ler(RELATORIOS + "/evolucao?mes=" + atual,
                visitante.token()), "$.meses");
        assertThat(evolucao).hasSize(12);
        for (int i = 0; i < 12; i++) {
            YearMonth mes = atual.minusMonths(11L - i);
            long receitas = somar(linhas, mes, true);
            long despesas = somar(linhas, mes, false);
            assertThat(receitas).as("receitas de " + mes).isPositive();
            assertThat(despesas).as("despesas de " + mes).isPositive();
            assertThat(evolucao.get(i)).containsEntry("mes", mes.toString());
            assertThat(numero(evolucao.get(i), "receitasCentavos")).isEqualTo(receitas);
            assertThat(numero(evolucao.get(i), "despesasCentavos")).isEqualTo(despesas);
            assertThat(numero(evolucao.get(i), "saldoCentavos")).isEqualTo(receitas - despesas);
        }
        for (YearMonth mes : List.of(atual.minusMonths(1), atual)) {
            conferirMes(visitante, linhas, mes);
        }
        List<String> prazos = JsonPath.read(ler(METAS, visitante.token()), "$[*].prazo");
        assertThat(prazos).hasSize(3).allMatch(prazo -> LocalDate.parse(prazo).isAfter(hoje));
    }

    private void conferirMes(Sessao visitante, List<Linha> linhas, YearMonth mes) throws Exception {
        Map<String, Long> gastos = linhas.stream()
                .filter(linha -> linha.valor() < 0 && YearMonth.from(linha.data()).equals(mes))
                .collect(Collectors.groupingBy(Linha::categoria, Collectors.summingLong(linha -> -linha.valor())));
        String token = visitante.token();

        Map<String, Object> resumo = JsonPath.read(ler(RELATORIOS + "/resumo?mes=" + mes, token), "$");
        assertThat(numero(resumo, "receitasCentavos")).isEqualTo(somar(linhas, mes, true));
        assertThat(numero(resumo, "despesasCentavos")).isEqualTo(somar(linhas, mes, false));
        long tresAnteriores = somar(linhas, mes.minusMonths(1), false) + somar(linhas, mes.minusMonths(2), false)
                + somar(linhas, mes.minusMonths(3), false);
        assertThat(numero(resumo, "mesesNaMedia")).isEqualTo(3);
        assertThat(numero(resumo, "mediaDespesasCentavos")).isBetween(tresAnteriores / 3, tresAnteriores / 3 + 1);

        String porCategoria = ler(RELATORIOS + "/gastos-por-categoria?mes=" + mes, token);
        List<Map<String, Object>> itens = JsonPath.read(porCategoria, "$.categorias");
        Map<String, Long> daApi = itens.stream().collect(Collectors.toMap(PainelDoVisitanteTest::nomeDaCategoria,
                item -> numero(item, "totalCentavos")));
        assertThat(daApi).isEqualTo(gastos);

        List<Map<String, Object>> orcamentos = JsonPath.read(ler(ORCAMENTOS + "?mes=" + mes, token), "$");
        assertThat(orcamentos).hasSize(5);
        for (Map<String, Object> orcamento : orcamentos) {
            assertThat(numero(orcamento, "gastoCentavos"))
                    .isEqualTo(gastos.getOrDefault(nomeDaCategoria(orcamento), 0L));
            assertThat(numero(orcamento, "limiteCentavos")).isPositive();
        }
        assertThat(orcamentos).extracting(orcamento -> orcamento.get("situacao"))
                .contains("OK", "ATENCAO", "ESTOURADO");
    }

    private List<Linha> linhasDe(long usuario) {
        return jdbc.query("select t.data, t.valor_centavos, coalesce(c.nome, 'nenhuma') from transacoes t "
                + "left join categorias c on c.id = t.categoria_id where t.usuario_id = ?",
                (linha, i) -> new Linha(linha.getObject(1, LocalDate.class), linha.getLong(2), linha.getString(3)),
                usuario);
    }

    private static long somar(List<Linha> linhas, YearMonth mes, boolean receitas) {
        return linhas.stream().filter(linha -> YearMonth.from(linha.data()).equals(mes))
                .filter(linha -> linha.valor() > 0 == receitas).mapToLong(linha -> Math.abs(linha.valor())).sum();
    }

    @SuppressWarnings("unchecked")
    private static String nomeDaCategoria(Map<String, Object> item) {
        Map<String, Object> categoria = (Map<String, Object>) item.get("categoria");
        return categoria == null ? "nenhuma" : (String) categoria.get("nome");
    }

    private static long numero(Map<String, Object> item, String campo) {
        return ((Number) item.get(campo)).longValue();
    }
}
