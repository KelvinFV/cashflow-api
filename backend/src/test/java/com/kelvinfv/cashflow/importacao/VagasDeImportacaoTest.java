package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import com.kelvinfv.cashflow.limites.Origem;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Os limites de trabalho simultâneo. A tabela presa pelo teste mantém os primeiros pedidos em andamento. */
class VagasDeImportacaoTest extends TesteComTransacoes {

    private static final byte[] FEIRA = extrato("10/03/2031;Feira;-10,00");
    private static final Origem CASA = new Origem("203.0.113.5", false);
    /** Todos parecem ter este endereço, então ele não tem limite próprio. */
    private static final Origem PROXY = new Origem("10.0.0.9", true);

    @Autowired
    private PlatformTransactionManager gerenciador;

    @Autowired
    private ImportacaoController controller;

    @Autowired
    private VagasDeImportacao vagasDaApi;

    private long daAna;
    private long daBia;

    @BeforeEach
    void criarContas() {
        daAna = novaConta(ana, "Banco");
        daBia = novaConta(bia, "Banco");
    }

    @AfterEach
    void voltarAEspera() {
        ReflectionTestUtils.setField(vagasDaApi, "espera", Duration.ofSeconds(5));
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
        assertThat(durante).extracting(MockHttpServletResponse::getStatus).containsExactly(409, 409, 409);
        assertThat(corpo(durante.getLast())).contains("Você já tem uma importação em andamento.");
        assertThat(contar("transacoes")).isEqualTo(2);
        assertThat(corpo(enviar(IMPORTACOES, daAna, tokenAna))).contains("\"gravadas\":0,\"duplicadas\":1");
    }

    /** Análise, prévia e importação dividem a mesma vaga da pessoa, e não atrapalham as outras. */
    @Test
    void deveDevolver409ParaQuemJaTemUmArquivoDepoisDeEsperarUmPouco() throws Exception {
        // Os 5 s de verdade empatariam com o tempo que a prévia espera pela tabela presa.
        ReflectionTestUtils.setField(vagasDaApi, "espera", Duration.ofMillis(300));
        List<MockHttpServletResponse> durante = new ArrayList<>();

        List<MockHttpServletResponse> primeira = comATabelaPresa("access exclusive",
                List.of(() -> enviar(IMPORTACOES + "/previa", daAna, tokenAna)), () -> {
                    durante.add(enviar(IMPORTACOES, daAna, tokenAna));
                    durante.add(enviarArquivo(IMPORTACOES + "/analise", FEIRA, null, tokenBia));
                });

        assertThat(durante).extracting(MockHttpServletResponse::getStatus).containsExactly(409, 200);
        assertThat(corpo(durante.getFirst())).contains("Você já tem um arquivo em análise.");
        assertThat(primeira.getFirst().getStatus()).isEqualTo(200);
        assertThat(enviar(IMPORTACOES + "/previa", daAna, tokenAna).getStatus()).isEqualTo(200);
    }

    /** A tela cancela a prévia ao pedir outra, mas a antiga segue no servidor: a nova espera, em vez de falhar. */
    @Test
    void deveAtenderOPedidoNovoQuandoOAntigoTermina() throws Exception {
        VagasDeImportacao vagas = new VagasDeImportacao(Duration.ofSeconds(10));
        CountDownLatch comecou = new CountDownLatch(1);
        CountDownLatch soltar = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<String> antigo = executor.submit(() -> vagas.conferir(1L, CASA, () -> {
                comecou.countDown();
                esperar(soltar);
                return "antigo";
            }));
            comecou.await();
            Future<String> novo = executor.submit(() -> vagas.importar(1L, CASA, () -> "novo"));
            assertThatThrownBy(() -> novo.get(200, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);

            soltar.countDown();

            assertThat(antigo.get(5, TimeUnit.SECONDS)).isEqualTo("antigo");
            assertThat(novo.get(5, TimeUnit.SECONDS)).isEqualTo("novo");
        }
    }

    @Test
    void deveRecusarNaHoraQuandoJaHaGenteDemaisEsperando() throws Exception {
        VagasDeImportacao vagas = new VagasDeImportacao(Duration.ofSeconds(3));
        try (ExecutorService executor = Executors.newFixedThreadPool(VagasDeImportacao.MAXIMO_ESPERANDO)) {
            vagas.conferir(1L, CASA, () -> {
                for (int i = 0; i < VagasDeImportacao.MAXIMO_ESPERANDO; i++) {
                    executor.submit(() -> vagas.conferir(1L, CASA, () -> "ok"));
                }
                await().atMost(Duration.ofSeconds(2)).until(() ->
                        ReflectionTestUtils.getField(vagas, "esperando").equals(VagasDeImportacao.MAXIMO_ESPERANDO));
                long inicio = System.nanoTime();
                assertThatThrownBy(() -> vagas.conferir(1L, CASA, () -> "ok")).isInstanceOf(ConflitoException.class);
                assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(1));
                return "ok";
            });
        }
        assertThat(vagas.<String>conferir(1L, CASA, () -> "ok")).isEqualTo("ok");
    }

    @Test
    void deveDarNoMaximoDuasVagasPorEnderecoMenosNoCompartilhado() {
        VagasDeImportacao vagas = new VagasDeImportacao();

        vagas.conferir(1L, CASA, () -> vagas.conferir(2L, CASA, () -> {
            assertThatThrownBy(() -> vagas.importar(3L, CASA, () -> "ok")).isInstanceOf(ServicoOcupadoException.class);
            assertThat(vagas.<String>importar(3L, new Origem("198.51.100.7", false), () -> "ok")).isEqualTo("ok");
            return vagas.conferir(4L, PROXY, () -> vagas.conferir(5L, PROXY, () -> "ok"));
        }));

        assertThat(vagas.<String>importar(3L, CASA, () -> "ok")).as("as vagas voltaram").isEqualTo("ok");
        assertThat(aninhar(vagas, VagasDeImportacao.MAXIMO_DE_ARQUIVOS)).as("só o total limita").isEqualTo("ok");
    }

    /** Cada pessoa vem de um /64 diferente do mesmo /48. */
    @Test
    void deveDarNoMaximoTresVagasPorRedeIpv6() {
        VagasDeImportacao vagas = new VagasDeImportacao();

        vagas.conferir(1L, daRede(1), () -> vagas.conferir(2L, daRede(2), () -> vagas.conferir(3L, daRede(3), () -> {
            assertThatThrownBy(() -> vagas.importar(4L, daRede(4), () -> "ok"))
                    .isInstanceOf(ServicoOcupadoException.class);
            return vagas.importar(4L, CASA, () -> "ok");
        })));

        assertThat(vagas.<String>importar(4L, daRede(4), () -> "ok")).as("as vagas voltaram").isEqualTo("ok");
    }

    private static Origem daRede(int casa) {
        return new Origem("2001:db8:1:" + casa + "/64", "2001:db8:1/48", false);
    }

    @Test
    void deveDevolver503ComTodasAsVagasDeArquivoOcupadas() throws Exception {
        List<MockHttpServletResponse> durante = new ArrayList<>();
        List<Callable<MockHttpServletResponse>> previas = new ArrayList<>();
        for (int i = 0; i < VagasDeImportacao.MAXIMO_DE_ARQUIVOS; i++) {
            Usuario dono = novoUsuario("pessoa" + i + "@exemplo.test");
            long conta = novaConta(dono, "Banco");
            String ip = "198.51.100." + i;
            previas.add(() -> enviarDe(ip, IMPORTACOES + "/previa", conta, tokenDe(dono)));
        }

        List<MockHttpServletResponse> primeiras = comATabelaPresa("access exclusive", previas, () -> {
            durante.add(enviarArquivo(IMPORTACOES + "/analise", FEIRA, null, tokenBia));
            durante.add(enviar(IMPORTACOES + "/previa", daBia, tokenBia));
            durante.add(enviar(IMPORTACOES, daBia, tokenBia));
            assertThatThrownBy(() -> controller.analisar(naoPodeSerCopiado(), null, bia.getId(), new MockHttpServletRequest()))
                    .isInstanceOf(ServicoOcupadoException.class);
            assertThatThrownBy(() -> controller.previa(naoPodeSerCopiado(), null, bia.getId(), new MockHttpServletRequest()))
                    .isInstanceOf(ServicoOcupadoException.class);
            assertThatThrownBy(() -> controller.importar(naoPodeSerCopiado(), null, bia.getId(), new MockHttpServletRequest()))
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
        assertThatThrownBy(() -> vagas.importar(1L, CASA, () -> {
            throw new OutOfMemoryError("simulado");
        })).isInstanceOf(OutOfMemoryError.class);
        assertThat(vagas.<String>importar(1L, CASA, () -> "ok")).isEqualTo("ok");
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
            assertThatThrownBy(() -> controller.importar(quebrado, pedido, ana.getId(), new MockHttpServletRequest()))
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
        return vezes == 0 ? "ok"
                : vagas.conferir((long) vezes, PROXY, () -> aninhar(vagas, vezes - 1));
    }

    private static void esperar(CountDownLatch sinal) {
        try {
            sinal.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException erro) {
            throw new IllegalStateException(erro);
        }
    }

    private MockHttpServletResponse enviarDe(String ip, String rota, long conta, String token) throws Exception {
        return executar(arquivo(rota, FEIRA, campos("contaId", conta, "layout", layout()), token).with(pedido -> {
            pedido.setRemoteAddr(ip);
            return pedido;
        }));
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
