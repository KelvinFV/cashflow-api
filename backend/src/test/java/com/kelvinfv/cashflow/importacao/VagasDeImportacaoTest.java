package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Os limites de trabalho simultâneo. A tabela presa pelo teste mantém os primeiros pedidos em andamento. */
class VagasDeImportacaoTest extends TesteComTransacoes {

    private static final byte[] FEIRA = extrato("10/03/2031;Feira;-10,00");

    @Autowired
    private PlatformTransactionManager gerenciador;

    @Autowired
    private ImportacaoController controller;

    private long daAna;
    private long daBia;

    @BeforeEach
    void criarContas() {
        daAna = novaConta(ana, "Banco");
        daBia = novaConta(bia, "Banco");
    }

    @Test
    void deveDevolver409NaHoraParaASegundaImportacaoDoMesmoUsuario() throws Exception {
        long outraConta = novaConta(ana, "Outra");
        List<MockHttpServletResponse> durante = new ArrayList<>();

        List<MockHttpServletResponse> primeiras = comATabelaPresa("share",
                List.of(() -> enviar(IMPORTACOES, daAna, tokenAna), () -> enviar(IMPORTACOES, daBia, tokenBia)), () -> {
                    durante.add(enviar(IMPORTACOES, daAna, tokenAna));
                    durante.add(enviar(IMPORTACOES, outraConta, tokenAna));
                    durante.add(enviar(IMPORTACOES + "/previa", daAna, tokenAna));
                });

        assertThat(primeiras).extracting(MockHttpServletResponse::getStatus).containsExactly(201, 201);
        assertThat(durante).extracting(MockHttpServletResponse::getStatus).containsExactly(409, 409, 200);
        assertThat(corpo(durante.getFirst())).contains("Você já tem uma importação em andamento.");
        assertThat(contar("transacoes")).isEqualTo(2);
        assertThat(corpo(enviar(IMPORTACOES, daAna, tokenAna))).contains("\"gravadas\":0,\"duplicadas\":1");
    }

    @Test
    void deveDevolver503ComTodasAsVagasDeArquivoOcupadas() throws Exception {
        List<MockHttpServletResponse> durante = new ArrayList<>();
        List<Callable<MockHttpServletResponse>> previas = new ArrayList<>();
        for (int i = 0; i < VagasDeImportacao.MAXIMO_DE_ARQUIVOS; i++) {
            previas.add(() -> enviar(IMPORTACOES + "/previa", daAna, tokenAna));
        }

        List<MockHttpServletResponse> primeiras = comATabelaPresa("access exclusive", previas, () -> {
            durante.add(enviarArquivo(IMPORTACOES + "/analise", FEIRA, null, tokenBia));
            durante.add(enviar(IMPORTACOES + "/previa", daBia, tokenBia));
            durante.add(enviar(IMPORTACOES, daBia, tokenBia));
            assertThatThrownBy(() -> controller.analisar(naoPodeSerCopiado(), null, bia.getId()))
                    .isInstanceOf(ServicoOcupadoException.class);
            assertThatThrownBy(() -> controller.previa(naoPodeSerCopiado(), null, bia.getId()))
                    .isInstanceOf(ServicoOcupadoException.class);
            assertThatThrownBy(() -> controller.importar(naoPodeSerCopiado(), null, bia.getId()))
                    .isInstanceOf(ServicoOcupadoException.class);
        });

        assertThat(primeiras).extracting(MockHttpServletResponse::getStatus).containsOnly(200);
        for (MockHttpServletResponse resposta : durante) {
            assertThat(resposta.getStatus()).isEqualTo(503);
            assertThat(resposta.getContentType()).startsWith("application/problem+json");
            assertThat(corpo(resposta)).contains("O servidor está ocupado com outros arquivos.");
        }
        // A importação recusada pelo 503 também devolveu a vaga da Bia.
        assertThat(enviar(IMPORTACOES, daBia, tokenBia).getStatus()).isEqualTo(201);
    }

    @Test
    void deveDevolverAsVagasQuandoOTrabalhoFalha() throws Exception {
        for (int i = 0; i <= VagasDeImportacao.MAXIMO_DE_ARQUIVOS; i++) {
            assertThat(enviarArquivo(IMPORTACOES, new byte[0], campos("contaId", daAna, "layout", layout()), tokenAna)
                    .getStatus()).isEqualTo(400);
            assertThat(enviar(IMPORTACOES, ID_INEXISTENTE, tokenAna).getStatus()).isEqualTo(404);
        }
        assertThat(enviar(IMPORTACOES, daAna, tokenAna).getStatus()).isEqualTo(201);

        VagasDeImportacao vagas = new VagasDeImportacao();
        assertThatThrownBy(() -> vagas.importar(1L, () -> {
            throw new OutOfMemoryError("simulado");
        })).isInstanceOf(OutOfMemoryError.class);
        assertThat(vagas.<String>importar(1L, () -> "ok")).isEqualTo("ok");
        assertThatThrownBy(() -> aninhar(vagas, VagasDeImportacao.MAXIMO_DE_ARQUIVOS + 1))
                .isInstanceOf(ServicoOcupadoException.class);
        assertThat(aninhar(vagas, VagasDeImportacao.MAXIMO_DE_ARQUIVOS)).isEqualTo("ok");
    }

    @Test
    void deveDevolverAVagaQuandoOArquivoNaoPodeSerLido() throws Exception {
        MockMultipartFile quebrado = new MockMultipartFile("arquivo", FEIRA) {
            @Override
            public byte[] getBytes() throws IOException {
                throw new IOException("simulado");
            }
        };
        ImportacaoRequest pedido = new ImportacaoRequest(daAna, new Layout(Separador.PONTO_E_VIRGULA,
                SeparadorDecimal.VIRGULA, true, 0, 1, 2, null, null, false), List.of());
        for (int i = 0; i <= VagasDeImportacao.MAXIMO_DE_ARQUIVOS; i++) {
            assertThatThrownBy(() -> controller.importar(quebrado, pedido, ana.getId()))
                    .isInstanceOf(UncheckedIOException.class);
        }
        assertThat(enviar(IMPORTACOES, daAna, tokenAna).getStatus()).isEqualTo(201);
    }

    /** O driver recebe o limite do application.yml, e o Hikari não o troca ao entregar a conexão. */
    @Test
    void deveLimitarAEsperaEmCadaConexao() {
        assertThat(jdbc.execute((Connection conexao) -> conexao.getNetworkTimeout())).isEqualTo(60_000);
    }

    /** Sem vaga, os bytes do arquivo nem são copiados. */
    private static MockMultipartFile naoPodeSerCopiado() {
        return new MockMultipartFile("arquivo", FEIRA) {
            @Override
            public byte[] getBytes() {
                throw new AssertionError("o arquivo foi copiado sem vaga");
            }
        };
    }

    private static String aninhar(VagasDeImportacao vagas, int vezes) {
        return vezes == 0 ? "ok" : vagas.processarArquivo(() -> aninhar(vagas, vezes - 1));
    }

    private MockHttpServletResponse enviar(String rota, long conta, String token) throws Exception {
        return enviarArquivo(rota, FEIRA, campos("contaId", conta, "layout", layout()), token);
    }

    @FunctionalInterface
    private interface Acao {
        void executar() throws Exception;
    }

    /** Roda a ação com todos os pedidos parados na tabela, depois a solta e devolve as respostas deles. */
    private List<MockHttpServletResponse> comATabelaPresa(String modo,
            List<Callable<MockHttpServletResponse>> pedidos, Acao durante) throws Exception {
        try (ExecutorService executor = Executors.newFixedThreadPool(pedidos.size())) {
            List<Future<MockHttpServletResponse>> futuros =
                    new TransactionTemplate(gerenciador).execute(transacao -> {
                        jdbc.execute("lock table transacoes in " + modo + " mode");
                        List<Future<MockHttpServletResponse>> enviados =
                                pedidos.stream().map(executor::submit).toList();
                        await().pollInSameThread().pollInterval(Duration.ofMillis(5)).atMost(Duration.ofSeconds(4))
                                .until(() -> bloqueadosPorEstaTransacao().size() == pedidos.size());
                        try {
                            durante.executar();
                        } catch (Exception erro) {
                            throw new AssertionError(erro);
                        }
                        assertThat(enviados).noneMatch(Future::isDone);
                        return enviados;
                    });
            List<MockHttpServletResponse> respostas = new ArrayList<>();
            for (Future<MockHttpServletResponse> futuro : futuros) {
                respostas.add(futuro.get(10, TimeUnit.SECONDS));
            }
            return respostas;
        }
    }
}
