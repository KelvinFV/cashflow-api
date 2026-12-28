package com.kelvinfv.cashflow.relatorios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TimeZone;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Agrupamentos, empates e o reflexo das alterações nas transações. */
class RelatorioAgrupamentoTest extends TesteDoPainel {

    private static final String GASTOS = RELATORIOS + "/gastos-por-categoria?mes=2031-03";
    private static final String MAIORES = RELATORIOS + "/maiores-estabelecimentos?mes=2031-03";

    @Autowired
    private PlatformTransactionManager gerenciador;

    private record Lancamento(LocalDate data, String descricao, long valor, Long categoria) {
    }

    @Test
    void deveDesempatarPeloNomeComOGastoSemCategoriaNoFim() throws Exception {
        long zelo = novaCategoria(ana, "Zelo");
        long bebe = novaCategoria(ana, "Bebê");
        for (Long categoria : new Long[] {null, zelo, mercado, bebe, lazer}) {
            lancar("2031-03-10", -100, categoria);
        }
        for (int i = 0; i < 3; i++) {
            assertThat(JsonPath.<List<Object>>read(ler(GASTOS), "$.categorias[*].categoria.nome"))
                    .containsExactly("Bebê", "Lazer", "Mercado", "Zelo");
            assertThat(ler(GASTOS)).endsWith("{\"categoria\":null,\"totalCentavos\":100,\"mediaCentavos\":null}]}");
        }
    }

    @Test
    void deveDesempatarEstabelecimentosPelaDescricaoTambemNoCorte() throws Exception {
        for (String descricao : List.of("Gama", "beta", "Ágata", "Alfa", "Delta")) {
            lancar("2031-03-10", descricao, -100, null);
        }
        lancar("2031-03-10", "Zeta", -101, null);

        assertThat(descricoes(MAIORES)).containsExactly("Zeta", "Ágata", "Alfa", "beta", "Delta");
        assertThat(descricoes(MAIORES + "&limite=3")).containsExactly("Zeta", "Ágata", "Alfa");
    }

    @Test
    void deveMostrarAEscritaMaisRecentePelaDataEDepoisPelaOrdemDeEntrada() throws Exception {
        lancar("2031-03-20", "Padaria São João", -1, null);
        lancar("2031-03-05", "PADARIA SAO JOAO", -20, null);
        lancar("2031-03-31", "padaria  são joão", 900, null);
        lancar("2031-04-01", "Padaria SÃO JOÃO", -300, null);
        lancar("2031-03-20", "Padaria", -7, null);
        assertThat(ler(MAIORES)).endsWith("[{\"descricao\":\"Padaria São João\",\"totalCentavos\":21,\"quantidade\":2},"
                + "{\"descricao\":\"Padaria\",\"totalCentavos\":7,\"quantidade\":1}]}");

        lancar("2031-03-20", "padaria\u00A0SÃO joão", -4, null);
        assertThat(ler(MAIORES)).contains(
                "{\"descricao\":\"padaria\u00A0SÃO joão\",\"totalCentavos\":25,\"quantidade\":3}");
    }

    @Test
    void deveRefletirEdicaoMudancaDeCategoriaEExclusao() throws Exception {
        novoOrcamento(ana, mercado, LocalDate.of(2031, 3, 1), 1_000);
        novoOrcamento(ana, lazer, LocalDate.of(2031, 3, 1), 1_000);
        long feira = lancar("2031-03-10", "Feira", -300, mercado);
        lancar("2031-03-11", "Cinema", -200, lazer);
        conferirGastos(300, 200, 0);

        assertThat(pedir(PUT, TRANSACOES + "/" + feira, campos("descricao", "cinema", "categoriaId", lazer))
                .getStatus()).isEqualTo(200);
        conferirGastos(0, 500, 0);
        assertThat(ler(MAIORES)).endsWith("[{\"descricao\":\"Cinema\",\"totalCentavos\":500,\"quantidade\":2}]}");

        assertThat(pedir(PUT, TRANSACOES + "/" + feira, campos("descricao", "Feira", "categoriaId", null))
                .getStatus()).isEqualTo(200);
        conferirGastos(0, 200, 300);
        assertThat(descricoes(MAIORES)).containsExactly("Feira", "Cinema");

        assertThat(pedir(DELETE, TRANSACOES + "/" + feira, null).getStatus()).isEqualTo(204);
        conferirGastos(0, 200, 0);
        assertThat(descricoes(MAIORES)).containsExactly("Cinema");
        assertThat(ler(RELATORIOS + "/resumo?mes=2031-03")).contains("\"despesasCentavos\":200,");
        assertThat(ler(RELATORIOS + "/evolucao?mes=2031-03")).contains("\"despesasCentavos\":200,");
    }

    @Test
    void deveRefletirMudancasNasCategoriasENasRegras() throws Exception {
        lancar("2031-03-10", "Feira", -300, null);
        lancar("2031-03-10", "Cinema", -200, lazer);
        novaRegra(ana, "feira", mercado, 1);

        assertThat(pedir(POST, REGRAS + "/reaplicar", null).getStatus()).isEqualTo(200);
        conferirGastos(300, 200, 0);

        assertThat(pedir(PUT, CATEGORIAS + "/" + mercado, campos("nome", "Compras do mês")).getStatus())
                .isEqualTo(200);
        assertThat(ler(GASTOS)).contains("{\"id\":" + mercado + ",\"nome\":\"Compras do mês\"}");

        assertThat(pedir(DELETE, CATEGORIAS + "/" + mercado, null).getStatus()).isEqualTo(204);
        conferirGastos(0, 200, 300);
        assertThat(ler(RELATORIOS + "/resumo?mes=2031-03")).contains("\"despesasCentavos\":500,");
    }

    /** Excluir a transação mais antiga encurta o histórico, e com ele a média. */
    @Test
    void deveRecalcularOsMesesDaMediaQuandoAPrimeiraTransacaoSai() throws Exception {
        long primeira = lancar("2031-01-10", -300, null);
        lancar("2031-02-10", -100, null);
        assertThat(ler(RELATORIOS + "/resumo?mes=2031-03"))
                .contains("\"mediaDespesasCentavos\":200,\"mesesNaMedia\":2");

        assertThat(pedir(DELETE, TRANSACOES + "/" + primeira, null).getStatus()).isEqualTo(204);

        assertThat(ler(RELATORIOS + "/resumo?mes=2031-03"))
                .contains("\"mediaDespesasCentavos\":100,\"mesesNaMedia\":1");
    }

    /** Dados sorteados com semente fixa e somados de novo em Java, com outra pessoa gastando nos mesmos meses. */
    @Test
    void devemBaterEntreSiEComASomaFeitaForaDoBanco() throws Exception {
        List<Lancamento> lancamentos = sortearLancamentos();
        YearMonth primeiro = YearMonth.of(2030, 11);
        List<Long> despesasPorMes = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            YearMonth mes = primeiro.plusMonths(i);
            novoOrcamento(ana, mercado, mes.atDay(1), 1_000_000);
            Predicate<Lancamento> doMes = item -> YearMonth.from(item.data()).equals(mes);
            long despesas = -somar(lancamentos, doMes.and(item -> item.valor() < 0));
            long receitas = somar(lancamentos, doMes.and(item -> item.valor() > 0));
            long noMercado = -somar(lancamentos,
                    doMes.and(item -> item.valor() < 0 && Long.valueOf(mercado).equals(item.categoria())));
            despesasPorMes.add(despesas);

            String resumo = ler(RELATORIOS + "/resumo?mes=" + mes);
            assertThat(numero(resumo, "$.despesasCentavos")).as("%s", mes).isEqualTo(despesas);
            assertThat(numero(resumo, "$.receitasCentavos")).isEqualTo(receitas);
            assertThat(numero(resumo, "$.saldoCentavos")).isEqualTo(receitas - despesas);

            String gastos = ler(RELATORIOS + "/gastos-por-categoria?mes=" + mes);
            assertThat(numero(gastos, "$.totalCentavos")).isEqualTo(despesas);
            assertThat(somaDe(gastos, "$.categorias[*].totalCentavos")).isEqualTo(despesas);
            assertThat(somaDe(gastos, "$.categorias[?(@.categoria.id == " + mercado + ")].totalCentavos"))
                    .isEqualTo(noMercado);
            assertThat(somaDe(ler(ORCAMENTOS + "?mes=" + mes), "$[*].gastoCentavos")).isEqualTo(noMercado);

            String maiores = ler(RELATORIOS + "/maiores-estabelecimentos?limite=20&mes=" + mes);
            assertThat(somaDe(maiores, "$.estabelecimentos[*].totalCentavos")).isEqualTo(despesas);
            assertThat(somaDe(maiores, "$.estabelecimentos[*].quantidade")).isEqualTo(
                    lancamentos.stream().filter(doMes.and(item -> item.valor() < 0)).count());
        }
        assertThat(despesasPorMes).doesNotContain(0L);
        String evolucao = ler(RELATORIOS + "/evolucao?mes=" + primeiro.plusMonths(13));
        assertThat(numeros(evolucao, "$.meses[*].despesasCentavos")).isEqualTo(despesasPorMes.subList(2, 14));
    }

    /** Kiritimati está 14 horas à frente do UTC, e Pago Pago, 11 atrás: um cast com fuso trocaria o dia. */
    @ParameterizedTest
    @ValueSource(strings = {"Pacific/Kiritimati", "Pacific/Pago_Pago", "America/Sao_Paulo", "UTC"})
    void naoDeveMudarComOFusoDaConexaoNemDaMaquina(String fuso) throws Exception {
        gravarNasPontasDosMeses();
        List<String> esperado = lerTudo();
        TimeZone original = TimeZone.getDefault();
        List<String> lido = new ArrayList<>();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone(fuso));
            // O MockMvc responde nesta mesma thread, então usa a conexão desta transação.
            new TransactionTemplate(gerenciador).executeWithoutResult(transacao -> {
                jdbc.execute("set local time zone '" + fuso + "'");
                try {
                    lido.addAll(lerTudo());
                    assertThat(jdbc.queryForObject("show time zone", String.class)).isEqualTo(fuso);
                    copiou(copiarPara("2031-04"), 1);
                    assertThat(pedir(POST, ORCAMENTOS, campos("mes", "2031-05", "categoriaId", mercado,
                            "limiteCentavos", 1)).getStatus()).isEqualTo(201);
                    assertThat(pedir(POST, METAS, campos("nome", "Viagem", "valorAlvoCentavos", 1,
                            "valorGuardadoCentavos", 0, "prazo", "2031-03-10")).getStatus()).isEqualTo(201);
                } catch (Exception erro) {
                    throw new AssertionError(erro);
                }
            });
        } finally {
            TimeZone.setDefault(original);
        }

        assertThat(lido).isEqualTo(esperado);
        assertThat(jdbc.queryForList("select mes::text from orcamentos order by mes", String.class))
                .containsExactly("2031-03-01", "2031-04-01", "2031-05-01");
        assertThat(jdbc.queryForObject("select prazo::text from metas", String.class)).isEqualTo("2031-03-10");
        assertThat(jdbc.queryForList("select distinct criado_em = timestamptz '2031-03-10 12:00:00.123456Z' "
                + "from orcamentos where mes > date '2031-03-01'", Boolean.class)).containsExactly(true);
    }

    @Test
    void naoDeveMudarComORelogio() throws Exception {
        gravarNasPontasDosMeses();
        List<String> esperado = lerTudo();

        relogio.avancar(Duration.ofDays(700));
        tokenAna = tokenDe(ana);

        assertThat(lerTudo()).isEqualTo(esperado);
    }

    private void gravarNasPontasDosMeses() {
        for (String data : List.of("2030-12-31", "2031-01-01", "2031-02-28", "2031-03-01", "2031-03-31",
                "2031-04-01")) {
            lancar(data, "Compra " + data, -LocalDate.parse(data).toEpochDay(), mercado);
        }
        novoOrcamento(ana, mercado, LocalDate.of(2031, 3, 1), 100_000);
    }

    private List<String> lerTudo() throws Exception {
        List<String> corpos = new ArrayList<>();
        for (String rota : List.of("/resumo", "/gastos-por-categoria", "/evolucao", "/maiores-estabelecimentos")) {
            corpos.add(ler(RELATORIOS + rota + "?mes=2031-03"));
        }
        corpos.add(ler(ORCAMENTOS + "?mes=2031-03"));
        return corpos;
    }

    private List<Lancamento> sortearLancamentos() {
        Random sorteio = new Random(42);
        Long[] categorias = {mercado, lazer, null};
        long contaDaBia = novaConta(bia, "Banco");
        List<Lancamento> lancamentos = new ArrayList<>();
        for (int i = 0; i < 160; i++) {
            LocalDate data = LocalDate.of(2030, 11, 1).plusDays(sorteio.nextInt(426));
            long valor = (1 + sorteio.nextInt(100_000)) * (sorteio.nextInt(4) == 0 ? 1L : -1L);
            Lancamento item = new Lancamento(data, "Loja " + sorteio.nextInt(8), valor,
                    categorias[sorteio.nextInt(3)]);
            lancar(data.toString(), item.descricao(), valor, item.categoria());
            novaTransacao(bia, contaDaBia, data, item.descricao(), -77, null, false);
            lancamentos.add(item);
        }
        return lancamentos;
    }

    private void conferirGastos(long noMercado, long noLazer, long semCategoria) throws Exception {
        String gastos = ler(GASTOS);
        assertThat(somaDe(gastos, "$.categorias[?(@.categoria.id == " + mercado + ")].totalCentavos"))
                .isEqualTo(noMercado);
        assertThat(somaDe(gastos, "$.categorias[?(@.categoria.id == " + lazer + ")].totalCentavos"))
                .isEqualTo(noLazer);
        assertThat(somaDe(gastos, "$.categorias[?(@.categoria == null)].totalCentavos")).isEqualTo(semCategoria);
        String orcamentos = ler(ORCAMENTOS + "?mes=2031-03");
        if (!orcamentos.equals("[]")) {
            assertThat(numeros(orcamentos, "$[*].gastoCentavos")).containsExactly(noLazer, noMercado);
        }
    }

    private List<String> descricoes(String rota) throws Exception {
        return JsonPath.read(ler(rota), "$.estabelecimentos[*].descricao");
    }

    private static long somar(List<Lancamento> lancamentos, Predicate<Lancamento> filtro) {
        return lancamentos.stream().filter(filtro).mapToLong(Lancamento::valor).sum();
    }

    private static long numero(String json, String caminho) {
        return JsonPath.<Number>read(json, caminho).longValue();
    }

    private static List<Long> numeros(String json, String caminho) {
        return JsonPath.<List<Number>>read(json, caminho).stream().map(Number::longValue).toList();
    }

    private static long somaDe(String json, String caminho) {
        return numeros(json, caminho).stream().mapToLong(Long::longValue).sum();
    }
}
