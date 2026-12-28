package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletResponse;

/** Arquivos com milhares de linhas: o limite, a velocidade da consulta e a gravação em mais de um lote. */
@ExtendWith(OutputCaptureExtension.class)
class ImportacaoGrandeTest extends TesteComTransacoes {

    /** Uma restrição que só existe durante o teste, para o PostgreSQL recusar uma linha no meio da gravação. */
    private static final String RESTRICAO = "ck_teste_falha_no_meio";

    private long conta;

    @BeforeEach
    void criarConta() {
        conta = novaConta(ana, "Banco");
    }

    @BeforeEach
    @AfterEach
    void apagarRestricao() {
        jdbc.execute("alter table transacoes drop constraint if exists " + RESTRICAO);
    }

    /**
     * O plano ruim lê todas as transações do dia para cada linha do arquivo: levou 13 s, contra 0,1 s do certo. O
     * PostgreSQL o escolhe quando as estatísticas são de antes da importação e só conhecem outro usuário. Por isso
     * a Bia tem muitas transações e o ANALYZE vem antes das da Ana.
     */
    @Test
    void deveAceitar5000LinhasEReconhecerTodasDepressa() throws Exception {
        long daBia = novaConta(bia, "Banco");
        jdbc.update("insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, "
                + "descricao_original, descricao_original_normalizada, valor_centavos, categoria_manual, criado_em) "
                + "select ?, ?, date '2026-12-01', 'Compra ' || n, 'COMPRA ' || n, 'Compra ' || n, 'COMPRA ' || n, "
                + "-100, false, now() "
                + "from generate_series(1, 20000) n", bia.getId(), daBia);
        jdbc.execute("analyze transacoes");
        byte[] arquivo = linhas(5_000, n -> "01/12/2026;Compra " + n + ";-1,00");

        importou(enviar(arquivo), 5_000, 0);
        long inicio = System.nanoTime();
        importou(enviar(arquivo), 0, 5_000);
        Duration duracao = Duration.ofNanos(System.nanoTime() - inicio);

        assertThat(duracao).isLessThan(Duration.ofSeconds(3));
        assertThat(contar("transacoes")).isEqualTo(25_000);
    }

    @Test
    void deveRecusar5001LinhasEmTodasAsRotas() throws Exception {
        byte[] arquivo = linhas(5_001, n -> "01/12/2026;Compra " + n + ";-1,00");

        for (String rota : List.of("/analise", "/previa", "")) {
            MockHttpServletResponse resposta = enviarArquivo(IMPORTACOES + rota, arquivo,
                    rota.equals("/analise") ? null : dados(), tokenAna);
            assertThat(resposta.getStatus()).as(rota).isEqualTo(400);
            assertThat(corpo(resposta)).contains("\"erros\":[{\"campo\":\"arquivo\",\"mensagem\":"
                    + "\"O arquivo passa de 5.000 linhas. Divida-o em partes menores.\"}]");
        }
        assertThat(contar("transacoes")).isZero();
    }

    /** São gravadas 1.000 linhas por lote, e a que falha é a 1.500. */
    @Test
    void naoDeveGravarNadaNemVazarDadosNoLogQuandoOSegundoLoteFalha(CapturedOutput log) throws Exception {
        jdbc.execute("alter table transacoes add constraint " + RESTRICAO + " check (valor_centavos <> -7654321)");
        novaTransacao(ana, conta, "Anterior", null, false);
        List<String> antes = fotografiaDoBanco();
        byte[] arquivo = linhas(2_500,
                n -> "01/12/2026;Sigilosa " + n + ";" + (n == 1_500 ? "-76.543,21" : "-98.765,43"));

        MockHttpServletResponse resposta = enviar(arquivo);

        assertThat(resposta.getStatus()).isEqualTo(500);
        assertThat(corpo(resposta)).contains("Ocorreu um erro inesperado.").doesNotContain(RESTRICAO);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
        // O nome da restrição mostra que o erro foi mesmo para o log capturado.
        assertThat(log.getAll()).contains(RESTRICAO).doesNotContainIgnoringCase("sigilosa")
                .doesNotContain("7654321", "9876543", "76.543,21", "98.765,43");

        apagarRestricao();
        importou(enviar(arquivo), 2_500, 0);
    }

    private MockHttpServletResponse enviar(byte[] arquivo) throws Exception {
        return enviarArquivo(IMPORTACOES, arquivo, dados(), tokenAna);
    }

    private Map<String, Object> dados() {
        return campos("contaId", conta, "layout", layout());
    }

    private static byte[] linhas(int quantidade, IntFunction<String> linha) {
        return extrato(IntStream.rangeClosed(1, quantidade).mapToObj(linha).toArray(String[]::new));
    }

    private static void importou(MockHttpServletResponse resposta, int gravadas, int duplicadas) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(201);
        assertThat(corpo(resposta)).isEqualTo("{\"gravadas\":" + gravadas + ",\"duplicadas\":" + duplicadas
                + ",\"erros\":0,\"ignoradas\":0}");
    }
}
