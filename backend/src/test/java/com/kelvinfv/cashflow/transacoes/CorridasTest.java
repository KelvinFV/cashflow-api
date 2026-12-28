package com.kelvinfv.cashflow.transacoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.categorias.RegraRequest;
import com.kelvinfv.cashflow.categorias.RegraService;
import com.kelvinfv.cashflow.contas.ContaService;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Operações simultâneas com a ordem forçada por disputar(): a primeira usa o service de verdade em uma transação
 * aberta, e a segunda chega pela API e fica bloqueada até a primeira ser confirmada.
 */
class CorridasTest extends TesteComTransacoes {

    private static final String EM_USO = "Os dados estão em uso por outra operação. Tente de novo em instantes.";

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private RegraService regras;

    @Autowired
    private TransacaoService transacoes;

    @Autowired
    private ContaService contas;

    @Autowired
    private PlatformTransactionManager gerenciador;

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
    void deveDesvincularTransacaoCriadaEnquantoACategoriaEraExcluida() throws Exception {
        MockHttpServletResponse exclusao = disputar(() -> transacoes.criar(novaTransacao(mercado), ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        assertThat(contar("transacoes")).isEqualTo(1);
        conferirCategoria(unicaTransacao(), null, false);
    }

    @Test
    void deveDesvincularTransacaoEditadaEnquantoACategoriaEraExcluida() throws Exception {
        long id = novaTransacao(ana, conta, "Feira", lazer, false);

        MockHttpServletResponse exclusao = disputar(
                () -> transacoes.editar(id, new EdicaoTransacaoRequest("Feira", mercado), ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        conferirCategoria(id, null, false);
    }

    /** Quem exclui bloqueia a categoria e depois mexe na transação. Na ordem contrária, cada um esperaria o outro. */
    @Test
    void naoDeveDarDeadlockAoCategorizarATransacaoDeUmaCategoriaSendoExcluida() throws Exception {
        long id = novaTransacao(ana, conta, "Feira", null, false);

        MockHttpServletResponse edicao = disputar(
                () -> jdbc.queryForList("select id from categorias where id = ? for update", mercado),
                () -> pedir(PUT, TRANSACOES + "/" + id, campos("descricao", "Feira", "categoriaId", mercado)),
                () -> jdbc.update("delete from transacoes where id = ?", id));

        assertThat(edicao.getStatus()).as(corpo(edicao)).isEqualTo(404);
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void deveApagarRegraCriadaEnquantoACategoriaEraExcluida() throws Exception {
        MockHttpServletResponse exclusao = disputar(
                () -> regras.criar(new RegraRequest("feira", mercado, 1), ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        assertThat(contar("regras")).isZero();
    }

    @Test
    void deveDevolver404AoUsarCategoriaQueAcabouDeSerExcluida() throws Exception {
        long transacao = novaTransacao(ana, conta, "Feira", null, false);
        long regra = novaRegra(ana, "feira", lazer, 1);
        Map<String, Object> novaRegra = campos("texto", "a", "prioridade", 1);
        Map<String, Object> novaTransacao = campos("contaId", conta, "data", "2031-03-10", "descricao", "Pix",
                "valorCentavos", 1);

        perdeParaAExclusao(POST, TRANSACOES, novaTransacao);
        perdeParaAExclusao(PUT, TRANSACOES + "/" + transacao, campos("descricao", "Editada"));
        perdeParaAExclusao(POST, REGRAS, novaRegra);
        perdeParaAExclusao(PUT, REGRAS + "/" + regra, novaRegra);

        assertThat(contar("transacoes")).isEqualTo(1);
        assertThat(linha("transacoes", transacao)).containsEntry("descricao", "Feira");
        assertThat(contar("regras")).isEqualTo(1);
        assertThat(linha("regras", regra)).containsEntry("texto", "feira").containsEntry("categoria_id", lazer);
    }

    @Test
    void deveDevolver409QuandoACategoriaDaRegraAcabouDeSerExcluida() throws Exception {
        novaRegra(ana, "feira", mercado, 1);

        MockHttpServletResponse lancamento = disputar(() -> categorias.excluir(mercado, ana.getId()),
                () -> pedir(POST, TRANSACOES, campos("contaId", conta, "data", "2031-03-10", "descricao", "Feira",
                        "valorCentavos", 1)));

        assertThat(lancamento.getStatus()).isEqualTo(409);
        assertThat(corpo(lancamento)).contains("As regras mudaram durante a operação. Tente de novo.");
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void deveDevolver409AoRenomearCategoriaQueAcabouDeSerExcluida() throws Exception {
        MockHttpServletResponse resposta = disputar(() -> categorias.excluir(mercado, ana.getId()),
                () -> pedir(PUT, CATEGORIAS + "/" + mercado, campos("nome", "Feira")));

        assertThat(resposta.getStatus()).isEqualTo(409);
    }

    @Test
    void deveDevolver404NaSegundaDeDuasExclusoesDaMesmaCategoria() throws Exception {
        MockHttpServletResponse segunda = disputar(() -> categorias.excluir(mercado, ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null));

        assertThat(segunda.getStatus()).isEqualTo(404);
    }

    @Test
    void deveDevolver404NaSegundaDeDuasExclusoesDaMesmaTransacao() throws Exception {
        long id = novaTransacao(ana, conta, "Feira", mercado, false);

        MockHttpServletResponse segunda = disputar(() -> transacoes.excluir(id, ana.getId()),
                () -> pedir(DELETE, TRANSACOES + "/" + id, null));

        assertThat(segunda.getStatus()).isEqualTo(404);
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void naoDeveExcluirContaQueAcabouDeReceberTransacao() throws Exception {
        MockHttpServletResponse exclusao = disputar(() -> transacoes.criar(novaTransacao(null), ana.getId()),
                () -> pedir(DELETE, CONTAS + "/" + conta, null));

        assertThat(exclusao.getStatus()).isEqualTo(409);
        assertThat(corpo(exclusao)).contains("Esta conta tem transações e não pode ser excluída.");
        assertThat(contar("contas")).isEqualTo(1);
        assertThat(contar("transacoes")).isEqualTo(1);
    }

    @Test
    void deveDevolver404AoLancarEmContaQueAcabouDeSerExcluida() throws Exception {
        MockHttpServletResponse lancamento = disputar(() -> contas.excluir(conta, ana.getId()),
                () -> pedir(POST, TRANSACOES, campos("contaId", conta, "data", "2031-03-10", "descricao", "Feira",
                        "valorCentavos", 1)));

        assertThat(lancamento.getStatus()).isEqualTo(404);
        assertThat(corpo(lancamento)).contains("Conta não encontrada.");
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void naoDeveSobrescreverEdicaoManualFeitaDuranteAReaplicacao() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long comCategoria = novaTransacao(ana, conta, "Feira", null, false);
        long semCategoria = novaTransacao(ana, conta, "Feira", lazer, false);

        MockHttpServletResponse reaplicacao = disputar(() -> {
            transacoes.editar(comCategoria, new EdicaoTransacaoRequest("Feira", lazer), ana.getId());
            transacoes.editar(semCategoria, new EdicaoTransacaoRequest("Feira", null), ana.getId());
        }, () -> pedir(POST, REGRAS + "/reaplicar", null));

        assertThat(reaplicacao.getStatus()).isEqualTo(200);
        assertThat(corpo(reaplicacao)).contains("\"alteradas\":0");
        conferirCategoria(comCategoria, lazer, true);
        conferirCategoria(semCategoria, null, true);
    }

    @Test
    void deveFicarComAEdicaoManualQueEsperouAReaplicacao() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long trocada = novaTransacao(ana, conta, "Feira", null, false);

        // Enviar "sem categoria" depois de a regra pôr uma é uma escolha: só o bloqueio na leitura percebe a troca.
        MockHttpServletResponse edicao = disputar(() -> regras.reaplicar(ana.getId()),
                () -> pedir(PUT, TRANSACOES + "/" + trocada, campos("descricao", "Feira", "categoriaId", null)));

        assertThat(edicao.getStatus()).isEqualTo(200);
        conferirCategoria(trocada, null, true);
    }

    @Test
    void deveReaplicarSemErroQuandoUmaCategoriaAcabouDeSerExcluida() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long id = novaTransacao(ana, conta, "Feira", null, false);

        MockHttpServletResponse reaplicacao = disputar(() -> categorias.excluir(mercado, ana.getId()),
                () -> pedir(POST, REGRAS + "/reaplicar", null));

        assertThat(reaplicacao.getStatus()).isEqualTo(200);
        assertThat(corpo(reaplicacao)).contains("\"analisadas\":1", "\"alteradas\":0");
        conferirCategoria(id, null, false);
    }

    @Test
    void deveDesvincularOQueAReaplicacaoCategorizouEnquantoACategoriaEraExcluida() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long id = novaTransacao(ana, conta, "Feira", null, false);

        MockHttpServletResponse exclusao = disputar(() -> regras.reaplicar(ana.getId()),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        conferirCategoria(id, null, false);
    }

    @Test
    void deveDevolver409NaHoraQuandoJaHaUmaReaplicacaoDoMesmoUsuario() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long id = novaTransacao(ana, conta, "Feira", null, false);
        List<Long> duracao = new ArrayList<>();

        MockHttpServletResponse segunda = responderDurante(() -> regras.reaplicar(ana.getId()), () -> {
            long inicio = System.nanoTime();
            MockHttpServletResponse resposta = pedir(POST, REGRAS + "/reaplicar", null);
            duracao.add(Duration.ofNanos(System.nanoTime() - inicio).toMillis());
            return resposta;
        });

        problema(segunda, 409, "Já existe uma reaplicação de regras em andamento. Aguarde ela terminar.");
        // Bem menos que a espera máxima por um bloqueio (5 s nos testes): a segunda nem entrou na fila.
        assertThat(duracao.getFirst()).isLessThan(1500);
        conferirCategoria(id, mercado, false);
        assertThat(pedir(POST, REGRAS + "/reaplicar", null).getStatus()).isEqualTo(200);
    }

    @Test
    void deveReaplicarParaUmUsuarioDuranteAReaplicacaoDeOutro() throws Exception {
        MockHttpServletResponse daBia = responderDurante(() -> regras.reaplicar(ana.getId()),
                () -> executar(requisicao(POST, REGRAS + "/reaplicar", tokenBia)));

        assertThat(daBia.getStatus()).isEqualTo(200);
    }

    @Test
    void deveDesistirDaReaplicacaoQuandoOutraOperacaoDemoraALiberarOsDados() throws Exception {
        novaRegra(ana, "feira", lazer, 1);
        long id = novaTransacao(ana, conta, "Feira", null, false);

        MockHttpServletResponse durante = comEsperaCurta(() -> responderDurante(
                () -> categorias.excluir(mercado, ana.getId()), () -> pedir(POST, REGRAS + "/reaplicar", null)));
        problema(durante, 409, EM_USO);

        // O mesmo quando o que está preso é uma transação, já dentro do UPDATE.
        durante = comEsperaCurta(() -> responderDurante(
                () -> jdbc.queryForList("select id from transacoes where id = ? for update", id),
                () -> pedir(POST, REGRAS + "/reaplicar", null)));
        problema(durante, 409, EM_USO);
        conferirCategoria(id, null, false);
    }

    @Test
    void deveDevolver409SemMudarNadaQuandoALinhaContinuaPresa() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long id = novaTransacao(ana, conta, "Feira", mercado, true);
        List<String> antes = fotografiaDoBanco();
        Runnable prenderTransacao = () -> jdbc.queryForList("select id from transacoes where id = ? for update", id);

        // A exclusão já bloqueou a categoria e para ao desvincular a transação.
        MockHttpServletResponse exclusao = comEsperaCurta(() -> responderDurante(prenderTransacao,
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null)));
        MockHttpServletResponse edicao = comEsperaCurta(() -> responderDurante(prenderTransacao,
                () -> pedir(PUT, TRANSACOES + "/" + id, campos("descricao", "Outra", "categoriaId", lazer))));

        problema(exclusao, 409, EM_USO);
        problema(edicao, 409, EM_USO);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
        assertThat(pedir(DELETE, CATEGORIAS + "/" + mercado, null).getStatus()).isEqualTo(204);
    }

    /** O modo exclusive deixa ler e barra qualquer escrita, inclusive o bloqueio de linhas. */
    @Test
    void deveDevolver409EmTodasAsEscritasQuandoAsTabelasContinuamPresas() throws Exception {
        long regra = novaRegra(ana, "feira", mercado, 1);
        long id = novaTransacao(ana, conta, "Feira", mercado, false);
        long perfil = novoPerfil(ana, "Banco");
        long orcamento = novoOrcamento(ana, mercado, DIA.withDayOfMonth(1), 100);
        long meta = novaMeta(ana, "Viagem", 100, 0, DIA);
        List<String> antes = fotografiaDoBanco();
        Map<String, Object> novoPerfil = perfil("Outro", layout());
        Map<String, Object> novaConta = campos("nome", "Outra", "tipo", "CORRENTE");
        Map<String, Object> novaRegra = campos("texto", "pix", "categoriaId", lazer, "prioridade", 1);
        Map<String, Object> novaMeta = campos("nome", "Outra", "valorAlvoCentavos", 1, "valorGuardadoCentavos", 0,
                "prazo", "2031-06-30");
        List<Callable<MockHttpServletResponse>> pedidos = List.of(
                () -> pedir(POST, "/api/auth/cadastro",
                        campos("nome", "Caio", "email", "caio@exemplo.test", "senha", "senha-ficticia-1")),
                () -> pedir(POST, CONTAS, novaConta),
                () -> pedir(PUT, CONTAS + "/" + conta, novaConta),
                () -> pedir(DELETE, CONTAS + "/" + conta, null),
                () -> pedir(POST, CATEGORIAS, campos("nome", "Outra")),
                () -> pedir(PUT, CATEGORIAS + "/" + mercado, campos("nome", "Outra")),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null),
                () -> pedir(POST, REGRAS, novaRegra),
                () -> pedir(PUT, REGRAS + "/" + regra, novaRegra),
                () -> pedir(DELETE, REGRAS + "/" + regra, null),
                () -> pedir(POST, REGRAS + "/reaplicar", null),
                () -> pedir(POST, TRANSACOES, campos("contaId", conta, "data", "2031-03-10", "descricao", "Pix",
                        "valorCentavos", 1)),
                () -> pedir(PUT, TRANSACOES + "/" + id, campos("descricao", "Outra", "categoriaId", lazer)),
                () -> pedir(DELETE, TRANSACOES + "/" + id, null),
                () -> pedir(POST, PERFIS, novoPerfil),
                () -> pedir(PUT, PERFIS + "/" + perfil, novoPerfil),
                () -> pedir(DELETE, PERFIS + "/" + perfil, null),
                () -> enviarArquivo(IMPORTACOES, extrato("10/03/2031;Pix;1,00"),
                        campos("contaId", conta, "layout", layout()), tokenAna),
                () -> pedir(POST, ORCAMENTOS, campos("mes", "2031-03", "categoriaId", lazer, "limiteCentavos", 1)),
                () -> pedir(PUT, ORCAMENTOS + "/" + orcamento, campos("limiteCentavos", 1)),
                () -> pedir(DELETE, ORCAMENTOS + "/" + orcamento, null),
                () -> pedir(POST, ORCAMENTOS + "/copiar", campos("mes", "2031-04")),
                () -> pedir(POST, METAS, novaMeta),
                () -> pedir(PUT, METAS + "/" + meta, novaMeta),
                () -> pedir(DELETE, METAS + "/" + meta, null));

        List<MockHttpServletResponse> respostas = comEsperaCurta(() -> comAsTabelasPresas(pedidos));

        assertThat(respostas).hasSameSizeAs(pedidos);
        for (MockHttpServletResponse resposta : respostas) {
            problema(resposta, 409, EM_USO);
        }
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    private List<MockHttpServletResponse> comAsTabelasPresas(List<Callable<MockHttpServletResponse>> pedidos) {
        List<MockHttpServletResponse> respostas = new ArrayList<>();
        // Nove por vez: com a transação que prende as tabelas, enchem o pool de dez conexões.
        try (ExecutorService executor = Executors.newFixedThreadPool(9)) {
            new TransactionTemplate(gerenciador).executeWithoutResult(transacao -> {
                jdbc.execute("lock table usuarios, contas, categorias, regras, transacoes, "
                        + "perfis_de_importacao, orcamentos, metas in exclusive mode");
                List<Future<MockHttpServletResponse>> futuros = pedidos.stream().map(executor::submit).toList();
                for (Future<MockHttpServletResponse> futuro : futuros) {
                    try {
                        respostas.add(futuro.get(30, TimeUnit.SECONDS));
                    } catch (Exception erro) {
                        throw new AssertionError("todas deveriam responder com as tabelas ainda presas", erro);
                    }
                }
            });
        }
        return respostas;
    }

    /** O cancelamento dá o mesmo erro do PostgreSQL (57014) que o statement_timeout, sem esperar os 10 s. */
    @Test
    void deveDevolver503SemMudarNadaQuandoAReaplicacaoECancelada() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long id = novaTransacao(ana, conta, "Feira", null, false);

        MockHttpServletResponse reaplicacao = disputar(() -> jdbc.execute("lock table transacoes in share mode"),
                () -> pedir(POST, REGRAS + "/reaplicar", null),
                () -> bloqueadosPorEstaTransacao().forEach(
                        pid -> jdbc.queryForObject("select pg_cancel_backend(?)", Boolean.class, pid)));

        problema(reaplicacao, 503, "A operação demorou demais e foi cancelada, sem alterar nada. Tente de novo mais tarde.");
        assertThat(corpo(reaplicacao)).contains("\"title\":\"Serviço indisponível\"");
        conferirCategoria(id, null, false);
    }

    @Test
    void naoDevePassarDoTetoDeRegrasComCriacoesSimultaneas() throws Exception {
        encherDeRegras(199);

        MockHttpServletResponse segunda = disputar(
                () -> regras.criar(new RegraRequest("última", mercado, 1), ana.getId()),
                () -> pedir(POST, REGRAS, campos("texto", "a mais", "categoriaId", lazer, "prioridade", 1)));

        problema(segunda, 409, "Você já tem 200 regras, o máximo permitido. Exclua uma para criar outra.");
        assertThat(contar("regras")).isEqualTo(200);
    }

    /** Criar regra, reaplicar e excluir categoria usam bloqueios diferentes: a ordem deles não pode formar deadlock. */
    @Test
    void deveCriarRegraDuranteAReaplicacaoSemEsperar() throws Exception {
        novaRegra(ana, "feira", mercado, 1);

        MockHttpServletResponse criacao = responderDurante(() -> regras.reaplicar(ana.getId()),
                () -> pedir(POST, REGRAS, campos("texto", "pix", "categoriaId", mercado, "prioridade", 1)));
        MockHttpServletResponse reaplicacao = responderDurante(
                () -> regras.criar(new RegraRequest("uber", mercado, 1), ana.getId()),
                () -> pedir(POST, REGRAS + "/reaplicar", null));

        assertThat(criacao.getStatus()).isEqualTo(201);
        assertThat(reaplicacao.getStatus()).isEqualTo(200);
    }

    private void encherDeRegras(int quantidade) {
        for (int i = 0; i < quantidade; i++) {
            novaRegra(ana, "regra " + i, mercado, 1);
        }
    }

    private static void problema(MockHttpServletResponse resposta, int status, String detalhe) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(status);
        assertThat(resposta.getContentType()).startsWith("application/problem+json");
        assertThat(corpo(resposta)).contains("\"detail\":\"" + detalhe + "\"");
    }

    /** Exclui uma categoria nova enquanto o pedido, que a usa, espera. */
    private void perdeParaAExclusao(HttpMethod metodo, String rota, Map<String, Object> pedido) throws Exception {
        long efemera = novaCategoria(ana, "Efêmera");
        pedido.put("categoriaId", efemera);

        MockHttpServletResponse resposta = disputar(() -> categorias.excluir(efemera, ana.getId()),
                () -> pedir(metodo, rota, pedido));

        assertThat(resposta.getStatus()).as("%s %s", metodo, rota).isEqualTo(404);
        assertThat(corpo(resposta)).contains("Categoria não encontrada.");
    }

    private NovaTransacaoRequest novaTransacao(Long categoria) {
        return new NovaTransacaoRequest(conta, DIA, "Feira", -1000L, categoria);
    }

    private MockHttpServletResponse pedir(HttpMethod metodo, String rota, Map<String, Object> corpo) throws Exception {
        return executar(corpo == null
                ? requisicao(metodo, rota, tokenAna) : requisicao(metodo, rota, tokenAna, corpo));
    }

    private long unicaTransacao() {
        return jdbc.queryForObject("select id from transacoes", Long.class);
    }

    private void conferirCategoria(long transacao, Long categoria, boolean manual) {
        assertThat(linha("transacoes", transacao)).containsEntry("categoria_id", categoria)
                .containsEntry("categoria_manual", manual);
    }
}
