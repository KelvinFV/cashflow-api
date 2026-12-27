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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Operações simultâneas com a ordem forçada por disputar(): a primeira usa o service de verdade em uma transação
 * aberta, e a segunda chega pela API e fica bloqueada até a primeira ser confirmada.
 */
class CorridasTest extends TesteComTransacoes {

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private RegraService regras;

    @Autowired
    private TransacaoService transacoes;

    @Autowired
    private ContaService contas;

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
        // Bem menos que a espera máxima por um bloqueio (2 s): a segunda nem entrou na fila.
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

        MockHttpServletResponse durante = responderDurante(() -> categorias.excluir(mercado, ana.getId()),
                () -> pedir(POST, REGRAS + "/reaplicar", null));
        problema(durante, 409, "Os dados estão em uso por outra operação. Tente de novo em instantes.");

        // O mesmo quando o que está preso é uma transação, já dentro do UPDATE.
        durante = responderDurante(
                () -> jdbc.queryForList("select id from transacoes where id = ? for update", id),
                () -> pedir(POST, REGRAS + "/reaplicar", null));
        problema(durante, 409, "Os dados estão em uso por outra operação. Tente de novo em instantes.");
        conferirCategoria(id, null, false);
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
