package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.categorias.AplicadorDeRegras;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.categorias.RegraService;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.contas.ContaRepository;
import com.kelvinfv.cashflow.contas.ContaService;
import com.kelvinfv.cashflow.limites.Origem;
import com.kelvinfv.cashflow.transacoes.NovaTransacaoRequest;
import com.kelvinfv.cashflow.transacoes.TransacaoService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * A confirmação da importação contra as outras operações, com a ordem forçada por disputar() e responderDurante().
 * A primeira confirmação roda pelo service e devolve a vaga antes de a transação do teste terminar. Assim, quando as
 * duas são importações, o que está em teste é o bloqueio da conta. A vaga está em VagasDeImportacaoTest.
 */
class CorridasDaImportacaoTest extends TesteComTransacoes {

    private static final Layout LAYOUT = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1, 2,
            null, null, false);

    private static final byte[] FEIRA = extrato("10/03/2031;Feira;-10,00");

    @Autowired
    private ImportacaoService importacoes;

    @Autowired
    private ContaService contas;

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private RegraService regras;

    @Autowired
    private TransacaoService transacoes;

    @Autowired
    private ContaRepository repositorioDeContas;

    @Autowired
    private Conferencia conferencia;

    @Autowired
    private ImportacaoRepository repositorio;

    @Autowired
    private PlatformTransactionManager gerenciador;

    private long conta;
    private long mercado;

    @BeforeEach
    void criarContaERegra() {
        conta = novaConta(ana, "Banco");
        mercado = novaCategoria(ana, "Mercado");
        novaRegra(ana, "feira", mercado, 1);
    }

    @Test
    void deveGravarSoOQueFaltaQuandoOutroArquivoSobrepostoAcabouDeEntrar() throws Exception {
        MockHttpServletResponse segunda = disputar(() -> importar(FEIRA),
                () -> enviar(extrato("10/03/2031;Feira;-10,00", "10/03/2031;Feira;-10,00", "11/03/2031;Pix;5,00")));

        importou(segunda, 2, 1);
        assertThat(contar("transacoes")).isEqualTo(3);
    }

    /** Sem categorias para bloquear, só o bloqueio da conta impede a duplicação. */
    @Test
    void naoDeveDuplicarComDuasConfirmacoesDeQuemNaoTemCategorias() throws Exception {
        jdbc.update("delete from categorias");

        importou(disputar(() -> importar(FEIRA), () -> enviar(FEIRA)), 0, 1);
        assertThat(contar("transacoes")).isEqualTo(1);
    }

    @Test
    void naoDeveEsperarAImportacaoDeOutroUsuario() throws Exception {
        long daBia = novaConta(bia, "Banco");
        novaCategoria(bia, "Mercado");

        importou(responderDurante(() -> importar(FEIRA), () -> enviarArquivo(IMPORTACOES, FEIRA,
                campos("contaId", daBia, "layout", layout()), tokenBia)), 1, 0);
        assertThat(contar("transacoes")).isEqualTo(2);
    }

    @Test
    void deveDevolver404QuandoAContaAcabouDeSerExcluida() throws Exception {
        MockHttpServletResponse importacao = disputar(() -> contas.excluir(conta, ana.getId()), () -> enviar(FEIRA));

        assertThat(importacao.getStatus()).isEqualTo(404);
        assertThat(corpo(importacao)).contains("Conta não encontrada.");
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void naoDeveExcluirAContaQueAcabouDeReceberAImportacao() throws Exception {
        MockHttpServletResponse exclusao = disputar(() -> importar(FEIRA),
                () -> pedir(DELETE, CONTAS + "/" + conta, null));

        assertThat(exclusao.getStatus()).isEqualTo(409);
        assertThat(corpo(exclusao)).contains("Esta conta tem transações e não pode ser excluída.");
        assertThat(contar("transacoes")).isEqualTo(1);
    }

    /** A regra some junto com a categoria, então a leitura das regras só pode acontecer depois da espera. */
    @Test
    void deveImportarSemCategoriaQuandoElaAcabouDeSerExcluida() throws Exception {
        MockHttpServletResponse importacao = disputar(() -> categorias.excluir(mercado, ana.getId()),
                () -> enviar(FEIRA));

        importou(importacao, 1, 0);
        conferirCategoria(null);
    }

    /**
     * A categoria e a regra surgem depois do bloqueio das outras categorias, são lidas e somem antes da gravação. Como
     * não dá para parar a importação entre os dois comandos, o teste entrega a ela as regras já lidas.
     */
    @Test
    void deveDevolverConflitoQuandoACategoriaSomeAntesDaGravacao() {
        AplicadorDeRegras lidas = regras.aplicador(ana.getId());
        categorias.excluir(mercado, ana.getId());
        RegraService antigas = new RegraService(null, null, null, null) {
            @Override
            public AplicadorDeRegras aplicadorComCategoriasBloqueadas(Long usuarioId) {
                return lidas;
            }
        };
        GravacaoDaImportacao gravacao = new GravacaoDaImportacao(repositorioDeContas, antigas, conferencia,
                repositorio, transacoes, relogio);
        List<LinhaLida> linhas = LeitorDeExtrato.ler(FEIRA, LAYOUT);

        assertThatThrownBy(() -> new TransactionTemplate(gerenciador).execute(
                transacao -> gravacao.gravar(linhas, conta, Set.of(), ana.getId())))
                .isInstanceOf(ConflitoException.class)
                .hasMessage("As regras mudaram durante a operação. Tente de novo.");
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void deveDesvincularOQueAImportacaoCategorizouEnquantoACategoriaEraExcluida() throws Exception {
        MockHttpServletResponse exclusao = disputar(() -> importar(FEIRA),
                () -> pedir(DELETE, CATEGORIAS + "/" + mercado, null));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        conferirCategoria(null);
    }

    @Test
    void deveReaplicarAsRegrasTambemNoQueAcabouDeSerImportado() throws Exception {
        long lazer = novaCategoria(ana, "Lazer");
        MockHttpServletResponse reaplicacao = disputar(() -> {
            importar(FEIRA);
            // Uma regra que passa na frente, criada depois que a importação já escolheu a categoria.
            novaRegra(ana, "fei", lazer, 0);
        }, () -> pedir(POST, REGRAS + "/reaplicar", null));

        assertThat(reaplicacao.getStatus()).isEqualTo(200);
        assertThat(corpo(reaplicacao)).contains("\"analisadas\":1", "\"alteradas\":1");
        conferirCategoria(lazer);
    }

    @Test
    void deveImportarDepoisDeEsperarAReaplicacao() throws Exception {
        novaTransacao(ana, conta, "Feira", null, false);

        importou(disputar(() -> regras.reaplicar(ana.getId()),
                () -> enviar(extrato("10/03/2031;Feira;-10,00", "10/03/2031;Feira;-10,00"))), 1, 1);

        assertThat(jdbc.queryForList("select categoria_id from transacoes", Long.class))
                .containsExactly(mercado, mercado);
    }

    @Test
    void deveLancarAMaoDuranteAImportacaoSemEsperar() throws Exception {
        MockHttpServletResponse lancamento = responderDurante(() -> importar(FEIRA),
                () -> pedir(POST, TRANSACOES, campos("contaId", conta, "data", "2031-03-10", "descricao", "Feira",
                        "valorCentavos", -500)));

        assertThat(lancamento.getStatus()).as(corpo(lancamento)).isEqualTo(201);
        assertThat(contar("transacoes")).isEqualTo(2);
    }

    @Test
    void deveImportarDuranteUmLancamentoManualSemEsperar() throws Exception {
        MockHttpServletResponse importacao = responderDurante(
                () -> transacoes.criar(new NovaTransacaoRequest(conta, DIA, "Pix", 500L, mercado), ana.getId()),
                () -> enviar(FEIRA));

        importou(importacao, 1, 0);
        assertThat(contar("transacoes")).isEqualTo(2);
    }

    @Test
    void deveRenomearAContaDepoisDaImportacao() throws Exception {
        MockHttpServletResponse alteracao = disputar(() -> importar(FEIRA),
                () -> pedir(PUT, CONTAS + "/" + conta, campos("nome", "Novo nome", "tipo", "CORRENTE")));

        assertThat(alteracao.getStatus()).isEqualTo(200);
        assertThat(contar("transacoes")).isEqualTo(1);
    }

    private void importar(byte[] arquivo) {
        assertThat(importacoes.importar(() -> arquivo, new ImportacaoRequest(conta, LAYOUT, List.of()), ana.getId(),
                new Origem("203.0.113.1", false))
                .gravadas()).isEqualTo(1);
    }

    private MockHttpServletResponse enviar(byte[] arquivo) throws Exception {
        return enviarArquivo(IMPORTACOES, arquivo, campos("contaId", conta, "layout", layout()), tokenAna);
    }

    private MockHttpServletResponse pedir(HttpMethod metodo, String rota, Map<String, Object> corpo) throws Exception {
        return executar(corpo == null
                ? requisicao(metodo, rota, tokenAna) : requisicao(metodo, rota, tokenAna, corpo));
    }

    private static void importou(MockHttpServletResponse resposta, int gravadas, int duplicadas) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(201);
        assertThat(corpo(resposta)).isEqualTo("{\"gravadas\":" + gravadas + ",\"duplicadas\":" + duplicadas
                + ",\"erros\":0,\"ignoradas\":0}");
    }

    /** Há uma transação só, e a importação nunca marca a categoria como manual. */
    private void conferirCategoria(Long categoria) {
        assertThat(jdbc.queryForMap("select categoria_id, categoria_manual from transacoes"))
                .containsEntry("categoria_id", categoria).containsEntry("categoria_manual", false);
    }
}
