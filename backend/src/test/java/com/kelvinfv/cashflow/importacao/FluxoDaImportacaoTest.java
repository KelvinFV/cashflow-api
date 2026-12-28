package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.RelogioAjustavel;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.util.RawValue;

/** Prévia e confirmação pela API: extratos de exemplo, deduplicação e linhas ignoradas. */
class FluxoDaImportacaoTest extends TesteComTransacoes {

    private static final Map<String, Object> AURORA =
            layout("colunaValor", null, "colunaDebito", 2, "colunaCredito", 3);

    /** Na fatura, a compra vem positiva. */
    private static final Map<String, Object> HORIZONTE =
            layout("separador", "VIRGULA", "decimal", "PONTO", "inverterSinal", true);

    private static final String CAFE = "22/11/2026;Café;-9,50";

    private long conta;

    @BeforeEach
    void criarConta() {
        conta = novaConta(ana, "Aurora");
    }

    /** Totais somados à parte, a partir dos arquivos de samples/. */
    @Test
    void deveImportarOsTresExtratosDeExemploComOsTotaisExatos() throws Exception {
        long cartao = novaConta(ana, "Horizonte");

        importou(importar(exemplo("banco-aurora.csv"), conta, AURORA), 31, 0, 1, 0);
        conferirTotais(conta, 31, -399_724, 498_542);

        importou(importar(exemplo("banco-aurora.csv"), conta, AURORA), 0, 31, 1, 0);
        conferirTotais(conta, 31, -399_724, 498_542);

        // Só as 13 linhas de dezembro são novas: 2.393,98 de débito e 5.080,00 de crédito.
        importou(importar(exemplo("banco-aurora-sobreposto.csv"), conta, AURORA), 13, 12, 0, 0);
        conferirTotais(conta, 44, -399_724 - 239_398, 498_542 + 508_000);

        importou(importar(exemplo("cartao-horizonte.csv"), cartao, HORIZONTE), 29, 0, 0, 0);
        conferirTotais(cartao, 29, -302_933, 135_000 + 2_990);
        importou(importar(exemplo("cartao-horizonte.csv"), cartao, HORIZONTE), 0, 29, 0, 0);
        conferirTotais(conta, 44, -639_122, 1_006_542);
        assertThat(contar("transacoes")).isEqualTo(73);
    }

    @Test
    void deveImportarOSobrepostoAntesDoCompleto() throws Exception {
        importou(importar(exemplo("banco-aurora-sobreposto.csv"), conta, AURORA), 25, 0, 0, 0);
        importou(importar(exemplo("banco-aurora.csv"), conta, AURORA), 19, 12, 1, 0);
        conferirTotais(conta, 44, -639_122, 1_006_542);
    }

    @Test
    void deveCategorizarPelasRegrasNaPreviaENaGravacao() throws Exception {
        long mercado = novaCategoria(ana, "Mercado");
        long estornos = novaCategoria(ana, "Estornos");
        long papelaria = novaCategoria(ana, "Papelaria");
        novaRegra(ana, "PAPELARIA lapis", papelaria, 2);
        novaRegra(ana, "estorno", estornos, 1);
        novaRegra(ana, "mercado", mercado, 3);

        String previa = corpo(prever(exemplo("banco-aurora.csv"), conta, AURORA));
        importar(exemplo("banco-aurora.csv"), conta, AURORA);

        assertThat(linhasDaCategoria(previa, "Mercado")).containsExactly(5, 14, 27);
        assertThat(linhasDaCategoria(previa, "Papelaria")).containsExactly(13);
        // "Estorno Papelaria Lápis de Cor" casa com as duas regras: vale a de prioridade 1.
        assertThat(linhasDaCategoria(previa, "Estornos")).containsExactly(18);
        assertThat(jdbc.queryForList("select categoria_id, count(*) as quantas, sum(valor_centavos)::bigint as total "
                + "from transacoes group by categoria_id"))
                .extracting(l -> l.get("categoria_id"), l -> l.get("quantas"), l -> l.get("total"))
                .containsExactlyInAnyOrder(tuple(mercado, 3L, -67_435L), tuple(papelaria, 1L, -3_645L),
                        tuple(estornos, 1L, 1_215L), tuple(null, 26L, 98_818L + 67_435 + 3_645 - 1_215));
        assertThat(jdbc.queryForObject("select count(*) from transacoes where categoria_manual", Long.class)).isZero();
    }

    @Test
    void deveMostrarNaPreviaCadaLinhaComoNoArquivo() throws Exception {
        MockHttpServletResponse previa = prever(exemplo("banco-aurora.csv"), conta, AURORA);

        assertThat(previa.getStatus()).isEqualTo(200);
        assertThat(corpo(previa)).contains("\"novas\":31", "\"duplicadas\":0", "\"erros\":1");
        List<Map<String, Object>> linhas = JsonPath.read(corpo(previa), "$.linhas");
        assertThat(linhas).extracting(linha -> linha.get("numero"))
                .isEqualTo(IntStream.rangeClosed(2, 33).boxed().toList());
        assertThat(linhas.getFirst()).containsAllEntriesOf(campos("situacao", "NOVA", "motivo", null,
                "data", "2026-11-01", "descricao", "Salário Oficina Horizonte", "valorCentavos", 485_000,
                "categoria", null));
        assertThat(linhas.get(17)).containsAllEntriesOf(campos("numero", 19, "situacao", "ERRO",
                "motivo", "A data é inválida. Use dd/mm/aaaa ou aaaa-mm-dd.", "data", null,
                "descricao", "Taxa com data impossível", "valorCentavos", -490, "categoria", null));
        assertThat(contar("transacoes")).isZero();
    }

    /** A tela traz desmarcada a linha com aviso; se a pessoa não a escolher, só a linha certa é gravada. */
    @Test
    void deveMostrarNaPreviaOValorPartidoPelaVirgula() throws Exception {
        byte[] arquivo = String.join("\n", "Data,Descrição,Valor,Saldo", "01/12/2026,PADARIA,-12,50,900.00",
                "01/12/2026,LOJA RUA X, 45,-12.50", "01/12/2026,FEIRA,-30.00,870.00", "01/12/2026,TOTAL,45,1234")
                .getBytes(StandardCharsets.UTF_8);
        Map<String, Object> layout = layout("separador", "VIRGULA", "decimal", "PONTO");

        String previa = corpo(prever(arquivo, conta, layout));

        assertThat(previa).contains("\"novas\":3,\"duplicadas\":0,\"erros\":1");
        List<Map<String, Object>> linhas = JsonPath.read(previa, "$.linhas");
        assertThat(linhas).extracting(l -> l.get("situacao"), l -> l.get("valorCentavos"), l -> l.get("aviso"))
                .containsExactly(tuple("ERRO", null, null),
                        tuple("NOVA", 4500, InterpretadorDeLinhas.VALOR_AMBIGUO), tuple("NOVA", -3000, null),
                        tuple("NOVA", 4500, "Parece um saldo ou total, e não uma transação."));
        assertThat((String) linhas.getFirst().get("motivo")).startsWith("A linha tem mais colunas que o cabeçalho.");

        importou(importar(arquivo, conta, layout, List.of(3, 5)), 1, 0, 1, 2);
        assertThat(jdbc.queryForObject("select valor_centavos from transacoes", Long.class)).isEqualTo(-3000);
    }

    @Test
    void deveGravarTodosOsCampos() throws Exception {
        importou(importar(extrato("01/12/2026;\"Café  Três\nIrmãos\";-9,50"), conta, layout()), 1, 0, 0, 0);

        assertThat(jdbc.queryForMap("select * from transacoes")).containsAllEntriesOf(campos(
                "usuario_id", ana.getId(), "conta_id", conta, "data", Date.valueOf("2026-12-01"),
                "descricao", "Café  Três Irmãos", "descricao_original", "Café  Três Irmãos",
                "descricao_normalizada", "CAFE TRES IRMAOS", "descricao_original_normalizada", "CAFE TRES IRMAOS",
                "valor_centavos", -950L, "categoria_id", null, "categoria_manual", false,
                "criado_em", Timestamp.from(RelogioAjustavel.INICIO.truncatedTo(ChronoUnit.MICROS))));
    }

    @Test
    void deveGravarAsDuasComprasIguaisDoMesmoDia() throws Exception {
        assertThat(situacoes(extrato(CAFE, CAFE), conta)).containsExactly("NOVA", "NOVA");
        importou(importar(extrato(CAFE, CAFE), conta, layout()), 2, 0, 0, 0);

        importou(importar(extrato(CAFE, CAFE), conta, layout()), 0, 2, 0, 0);
        importou(importar(extrato(CAFE, CAFE, CAFE), conta, layout()), 1, 2, 0, 0);
        assertThat(contar("transacoes")).isEqualTo(3);
    }

    @Test
    void deveMarcarSoUmaComoDuplicadaQuandoUmaDasDuasJaExiste() throws Exception {
        importar(extrato(CAFE), conta, layout());

        assertThat(situacoes(extrato(CAFE, CAFE), conta)).containsExactly("DUPLICADA", "NOVA");
        importou(importar(extrato(CAFE, CAFE), conta, layout()), 1, 1, 0, 0);
        assertThat(contar("transacoes")).isEqualTo(2);
    }

    /** A comparação usa data, valor e descrição, sem diferença de acento, caixa ou espaços. */
    @Test
    void deveCompararDataValorEDescricaoNormalizada() throws Exception {
        importar(extrato(CAFE), conta, layout());

        assertThat(situacoes(extrato("2026-11-22;  CAFE ;-R$ 9,5", "23/11/2026;Café;-9,50", "22/11/2026;Café;9,50",
                "22/11/2026;Café;-9,51", "22/11/2026;Cafés;-9,50"), conta))
                .containsExactly("DUPLICADA", "NOVA", "NOVA", "NOVA", "NOVA");
    }

    @Test
    void deveContinuarDuplicadaDepoisDeEditada() throws Exception {
        long categoria = novaCategoria(ana, "Lazer");
        importar(extrato(CAFE), conta, layout());
        long id = jdbc.queryForObject("select id from transacoes", Long.class);
        assertThat(executar(requisicao(PUT, TRANSACOES + "/" + id, tokenAna,
                campos("descricao", "Lanche com a Bia", "categoriaId", categoria))).getStatus()).isEqualTo(200);

        importou(importar(extrato(CAFE), conta, layout()), 0, 1, 0, 0);
        assertThat(situacoes(extrato("22/11/2026;Lanche com a Bia;-9,50"), conta)).containsExactly("NOVA");
        assertThat(linha("transacoes", id)).containsEntry("descricao", "Lanche com a Bia")
                .containsEntry("categoria_id", categoria).containsEntry("categoria_manual", true);
    }

    @Test
    void deveContarATransacaoLancadaAMao() throws Exception {
        assertThat(executar(requisicao(POST, TRANSACOES, tokenAna, campos("contaId", conta, "data", "2026-11-22",
                "descricao", "Café", "valorCentavos", -950))).getStatus()).isEqualTo(201);

        assertThat(situacoes(extrato(CAFE, CAFE), conta)).containsExactly("DUPLICADA", "NOVA");
        importou(importar(extrato(CAFE), conta, layout()), 0, 1, 0, 0);
    }

    @Test
    void naoDeveTratarComoDuplicataACompraDeOutraConta() throws Exception {
        long outra = novaConta(ana, "Outra");
        importar(extrato(CAFE), conta, layout());

        importou(importar(extrato(CAFE), outra, layout()), 1, 0, 0, 0);
        importou(importar(extrato(CAFE), outra, layout()), 0, 1, 0, 0);
        assertThat(jdbc.queryForList("select conta_id from transacoes order by id", Long.class))
                .containsExactly(conta, outra);
    }

    @Test
    void deveVoltarComoNovaATransacaoApagada() throws Exception {
        importar(extrato(CAFE, CAFE), conta, layout());
        long id = jdbc.queryForObject("select min(id) from transacoes", Long.class);
        assertThat(executar(requisicao(DELETE, TRANSACOES + "/" + id, tokenAna)).getStatus()).isEqualTo(204);

        assertThat(situacoes(extrato(CAFE, CAFE), conta)).containsExactly("DUPLICADA", "NOVA");
        importou(importar(extrato(CAFE, CAFE), conta, layout()), 1, 1, 0, 0);
    }

    /** Linhas do arquivo: 2 duplicada, 3 com erro, 4 a 6 novas. Só as novas contam como ignoradas. */
    @Test
    void deveIgnorarSoAsLinhasNovasPedidas() throws Exception {
        importar(extrato(CAFE), conta, layout());
        byte[] arquivo = extrato(CAFE, "31/11/2026;Taxa;-1,00", "23/11/2026;Feira;-2,00", "24/11/2026;Pix;3,00",
                "25/11/2026;Luz;-4,00");

        importou(importar(arquivo, conta, layout(), List.of(2, 3, 5, 5, 5, 999, 0, -1, Long.MAX_VALUE)), 2, 1, 1, 1);

        assertThat(descricoesGravadas()).containsExactly("Café", "Feira", "Luz");
        assertThat(situacoes(arquivo, conta)).containsExactly("DUPLICADA", "ERRO", "DUPLICADA", "NOVA", "DUPLICADA");
    }

    @Test
    void deveIgnorarSoUmaDasComprasIguais() throws Exception {
        importou(importar(extrato(CAFE, CAFE), conta, layout(), List.of(2)), 1, 0, 0, 1);

        assertThat(contar("transacoes")).isEqualTo(1);
    }

    /** O número é a linha física: um registro com quebra entre aspas e uma linha em branco deslocam os seguintes. */
    @Test
    void deveIgnorarPeloNumeroDaLinhaFisica() throws Exception {
        byte[] arquivo = extrato("22/11/2026;\"Café\nda manhã\";-1,00", "", "23/11/2026;Feira;-2,00",
                "24/11/2026;Pix;3,00");

        assertThat(JsonPath.<List<Integer>>read(corpo(prever(arquivo, conta, layout())), "$.linhas[*].numero"))
                .containsExactly(2, 5, 6);
        importou(importar(arquivo, conta, layout(), List.of(5)), 2, 0, 0, 1);
        assertThat(descricoesGravadas()).containsExactly("Café da manhã", "Pix");
    }

    @Test
    void deveResponder201SemGravarNadaQuandoTodasSaoIgnoradas() throws Exception {
        importou(importar(extrato(CAFE), conta, layout(), List.of(2)), 0, 0, 0, 1);

        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void deveAceitarIgnorarNuloOuAusente() throws Exception {
        importou(importar(extrato(CAFE), conta, layout(), null), 1, 0, 0, 0);
        importou(enviarArquivo(IMPORTACOES, extrato(CAFE), campos("contaId", conta, "layout", layout()), tokenAna),
                0, 1, 0, 0);
    }

    @Test
    void deveDescartarOsNulosDeIgnorar() throws Exception {
        importou(importar(extrato(CAFE), conta, layout(), Arrays.asList(null, 2, null)), 0, 0, 0, 1);
        assertThat(contar("transacoes")).isZero();
    }

    /** Validar cada elemento custava um tempo quadrático. Pelo Tomcat, a parte "dados" nem chega a este tamanho. */
    @Test
    void deveResponderDepressaCom200MilNulosParaIgnorar() throws Exception {
        long inicio = System.nanoTime();
        importou(importar(extrato(CAFE), conta, layout(), Collections.nCopies(200_000, null)), 1, 0, 0, 0);

        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void deveAvisarNasLinhasNovasDeSaldoOuTotal() throws Exception {
        byte[] arquivo = extrato("22/11/2026;Saldo anterior;100,00", "22/11/2026;TOTAL;-9,50",
                "22/11/2026;S A L D O;5,00", "22/11/2026;Totalpass;-1,00", "22/11/2026;Pix saldo;2,00",
                "31/11/2026;Saldo;1,00");

        String aviso = "Parece um saldo ou total, e não uma transação.";
        assertThat(JsonPath.<List<String>>read(corpo(prever(arquivo, conta, layout())), "$.linhas[*].aviso"))
                .containsExactly(aviso, aviso, aviso, null, null, null);
        importar(arquivo, conta, layout());
        assertThat(JsonPath.<List<String>>read(corpo(prever(arquivo, conta, layout())), "$.linhas[*].aviso"))
                .hasSize(6).containsOnlyNulls();
    }

    @Test
    void deveDevolver415ComOTipoCertoNaParteDados() throws Exception {
        MockHttpServletResponse resposta = mvc.perform(multipart(IMPORTACOES + "/previa")
                .file(new MockMultipartFile("arquivo", extrato(CAFE)))
                .file(new MockMultipartFile("dados", "", "text/plain", new byte[] {'x'}))
                .header("Authorization", "Bearer " + tokenAna)).andReturn().getResponse();

        assertThat(resposta.getStatus()).isEqualTo(415);
        assertThat(corpo(resposta)).contains("A parte \\\"dados\\\" precisa ser enviada como application/json.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.5", "\"dois\"", "99999999999999999999"})
    void deveRecusarParaIgnorarOQueNaoEInteiro(String numero) throws Exception {
        recusou(importar(extrato(CAFE), conta, layout(), List.of(new RawValue(numero))), "ignorar.[0]",
                "Valor inválido.");
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void deveAceitarAte5000LinhasParaIgnorar() throws Exception {
        List<Long> numeros = LongStream.rangeClosed(3, 5_002).boxed().collect(Collectors.toCollection(ArrayList::new));
        assertThat(numeros).hasSize(5_000);
        importou(importar(extrato(CAFE, CAFE), conta, layout(), numeros), 1, 0, 0, 1);

        numeros.add(1L);
        recusou(importar(extrato("01/01/2026;Outra;1,00"), conta, layout(), numeros), "ignorar",
                "São aceitas no máximo 5000 linhas para ignorar.");
        assertThat(contar("transacoes")).isEqualTo(1);
    }

    @Test
    void deveApontarACausaQuandoOArquivoNaoServe() throws Exception {
        for (String rota : List.of("/analise", "/previa", "")) {
            Map<String, Object> dados = rota.equals("/analise")
                    ? null : campos("contaId", conta, "layout", layout());
            for (byte[] arquivo : List.of(new byte[0], " \r\n ".getBytes(StandardCharsets.UTF_8), new byte[] {1, 0, 2},
                    "data;descricao;valor".getBytes(StandardCharsets.UTF_8))) {
                MockHttpServletResponse resposta = enviarArquivo(IMPORTACOES + rota, arquivo, dados, tokenAna);
                assertThat(resposta.getStatus()).as("%s: %s", rota, corpo(resposta)).isEqualTo(400);
                assertThat(corpo(resposta)).contains("\"erros\":[{\"campo\":\"arquivo\",");
            }
        }
    }

    private MockHttpServletResponse importar(byte[] arquivo, long conta, Map<String, Object> layout) throws Exception {
        return importar(arquivo, conta, layout, List.of());
    }

    private MockHttpServletResponse importar(byte[] arquivo, long conta, Map<String, Object> layout, List<?> ignorar)
            throws Exception {
        return enviarArquivo(IMPORTACOES, arquivo, campos("contaId", conta, "layout", layout, "ignorar", ignorar),
                tokenAna);
    }

    private MockHttpServletResponse prever(byte[] arquivo, long conta, Map<String, Object> layout) throws Exception {
        return enviarArquivo(IMPORTACOES + "/previa", arquivo, campos("contaId", conta, "layout", layout), tokenAna);
    }

    /** A prévia não grava, então serve para conferir a situação de cada linha. */
    private List<String> situacoes(byte[] arquivo, long conta) throws Exception {
        return JsonPath.read(corpo(prever(arquivo, conta, layout())), "$.linhas[*].situacao");
    }

    private static List<Integer> linhasDaCategoria(String previa, String categoria) {
        return JsonPath.read(previa, "$.linhas[?(@.categoria.nome == '" + categoria + "')].numero");
    }

    private List<String> descricoesGravadas() {
        return jdbc.queryForList("select descricao from transacoes order by id", String.class);
    }

    private static void importou(MockHttpServletResponse resposta, int gravadas, int duplicadas, int erros,
            int ignoradas) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(201);
        assertThat(corpo(resposta)).isEqualTo("{\"gravadas\":" + gravadas + ",\"duplicadas\":" + duplicadas
                + ",\"erros\":" + erros + ",\"ignoradas\":" + ignoradas + "}");
    }

    private static void recusou(MockHttpServletResponse resposta, String campo, String mensagem) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(400);
        assertThat(corpo(resposta))
                .contains("\"erros\":[{\"campo\":\"" + campo + "\",\"mensagem\":\"" + mensagem + "\"}]");
    }

    private void conferirTotais(long conta, long quantidade, long despesas, long receitas) {
        assertThat(jdbc.queryForMap("select count(*) as quantidade, "
                + "(sum(valor_centavos) filter (where valor_centavos < 0))::bigint as despesas, "
                + "(sum(valor_centavos) filter (where valor_centavos > 0))::bigint as receitas "
                + "from transacoes where conta_id = ?", conta)).containsAllEntriesOf(
                campos("quantidade", quantidade, "despesas", despesas, "receitas", receitas));
    }
}
