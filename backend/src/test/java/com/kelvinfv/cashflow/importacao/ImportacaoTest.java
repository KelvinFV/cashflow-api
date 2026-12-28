package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.limites.Origem;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** Os fluxos principais com o banco de verdade. Os limites do multipart dependem do Tomcat e não aparecem aqui. */
class ImportacaoTest extends TesteComTransacoes {

    private static final Layout AURORA = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1,
            null, 2, 3, false);

    private static final Origem ORIGEM = new Origem("203.0.113.1", false);

    @Autowired
    private ImportacaoService importacoes;

    private long conta;
    private long mercado;

    @BeforeEach
    void criarContaERegra() {
        conta = novaConta(ana, "Aurora");
        mercado = novaCategoria(ana, "Mercado");
        novaRegra(ana, "mercado", mercado, 1);
    }

    @Test
    void devePreverSemGravarEDepoisImportarSoAsNovas() throws Exception {
        byte[] aurora = exemplo("banco-aurora.csv");

        MockHttpServletResponse previa = enviar(IMPORTACOES + "/previa", aurora, tokenAna);
        assertThat(previa.getStatus()).as(corpo(previa)).isEqualTo(200);
        assertThat(corpo(previa)).contains("\"novas\":31,\"duplicadas\":0,\"erros\":1",
                "\"categoria\":{\"id\":" + mercado + ",\"nome\":\"Mercado\"}");
        assertThat(contar("transacoes")).isZero();

        importou(enviar(IMPORTACOES, aurora, tokenAna), 31, 0, 1);
        importou(enviar(IMPORTACOES, aurora, tokenAna), 0, 31, 1);
        importou(enviar(IMPORTACOES, exemplo("banco-aurora-sobreposto.csv"), tokenAna), 13, 12, 0);
        assertThat(contar("transacoes")).isEqualTo(44);
        assertThat(jdbc.queryForObject("select count(*) from transacoes where categoria_id = ? and not categoria_manual "
                + "and valor_centavos < 0", Long.class, mercado)).isEqualTo(4);
    }

    @Test
    void deveReconhecerTransacaoRenomeada() throws Exception {
        enviar(IMPORTACOES, exemplo("banco-aurora.csv"), tokenAna);
        jdbc.update("update transacoes set descricao = 'Outra', descricao_normalizada = 'OUTRA'");

        importou(enviar(IMPORTACOES, exemplo("banco-aurora.csv"), tokenAna), 0, 31, 1);
    }

    /**
     * A primeira já devolveu a vaga, mas a transação dela continua aberta, como aconteceria com a API em duas
     * instâncias: quem impede a duplicação é o bloqueio da conta. A vaga está em VagasDeImportacaoTest.
     */
    @Test
    void naoDeveDuplicarQuandoAOutraConfirmacaoAindaNaoFoiGravada() throws Exception {
        byte[] aurora = exemplo("banco-aurora.csv");
        ImportacaoRequest pedido = new ImportacaoRequest(conta, AURORA, List.of());

        MockHttpServletResponse segunda = disputar(() -> importacoes.importar(() -> aurora, pedido, ana.getId(), ORIGEM),
                () -> enviar(IMPORTACOES, aurora, tokenAna));

        importou(segunda, 0, 31, 1);
        assertThat(contar("transacoes")).isEqualTo(31);
    }

    /** O bloqueio aqui só atinge o INSERT em lote, que não passa pelo Hibernate. */
    @Test
    void deveDevolver409QuandoAGravacaoEsperaDemais() throws Exception {
        MockHttpServletResponse resposta = comEsperaCurta(() -> responderDurante(
                () -> jdbc.execute("lock table transacoes in share mode"),
                () -> enviar(IMPORTACOES, exemplo("banco-aurora.csv"), tokenAna)));

        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(409);
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void naoDeveAceitarContaDeOutroUsuario() throws Exception {
        for (String rota : List.of(IMPORTACOES + "/previa", IMPORTACOES)) {
            assertThat(enviar(rota, exemplo("banco-aurora.csv"), tokenBia).getStatus()).isEqualTo(404);
        }
        assertThat(contar("transacoes")).isZero();
    }

    /** Cada sílaba coreana vira três caracteres na normalização: é a maior chave que o índice pode receber. */
    @Test
    void deveCaberNoIndiceAMaiorDescricaoPossivel() throws Exception {
        String descricao = IntStream.range(0, 255).mapToObj(i -> String.valueOf((char) (0xAC01 + i * 41 % 11_000)))
                .collect(Collectors.joining());
        byte[] arquivo = ("data;descricao;debito;credito\n01/12/2026;" + descricao + ";1,00;")
                .getBytes(StandardCharsets.UTF_8);

        importou(enviar(IMPORTACOES, arquivo, tokenAna), 1, 0, 0);
        importou(enviar(IMPORTACOES, arquivo, tokenAna), 0, 1, 0);
    }

    private MockHttpServletResponse enviar(String rota, byte[] arquivo, String token) throws Exception {
        Map<String, Object> dados = campos("contaId", conta, "layout", campos("separador", "PONTO_E_VIRGULA",
                "decimal", "VIRGULA", "temCabecalho", true, "colunaData", 0, "colunaDescricao", 1, "colunaValor", null,
                "colunaDebito", 2, "colunaCredito", 3, "inverterSinal", false));
        return enviarArquivo(rota, arquivo, dados, token);
    }

    private static void importou(MockHttpServletResponse resposta, int gravadas, int duplicadas, int erros)
            throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(201);
        assertThat(corpo(resposta)).isEqualTo("{\"gravadas\":" + gravadas + ",\"duplicadas\":" + duplicadas
                + ",\"erros\":" + erros + ",\"ignoradas\":0}");
    }
}
