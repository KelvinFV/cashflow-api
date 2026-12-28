package com.kelvinfv.cashflow.apoio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.kelvinfv.cashflow.auth.TokenService;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.auth.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base de todos os testes que sobem o Spring. As subclasses não devem acrescentar configuração
 * (@MockitoBean, @Import, properties...): com a mesma configuração, o contexto é criado uma vez só.
 */
@SpringBootTest(properties = "cashflow.cors.origens=" + TesteDeIntegracao.ORIGEM_PERMITIDA + ",http://localhost:5173")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(RelogioDeTesteConfig.class)
public abstract class TesteDeIntegracao {

    public static final String ORIGEM_PERMITIDA = "https://app.exemplo.test";

    private static final String BANCO_DE_TESTE = "cashflow_test";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected RelogioAjustavel relogio;

    @Autowired
    protected UsuarioRepository usuarios;

    @Autowired
    protected TokenService tokens;

    @Autowired
    private JsonMapper json;

    @Autowired
    private PlatformTransactionManager gerenciadorDeTransacoes;

    @BeforeEach
    void limparBancoERelogio() {
        // Trava de segurança: nunca limpar outro banco, mesmo com a configuração errada.
        String banco = jdbc.queryForObject("select current_database()", String.class);
        if (!BANCO_DE_TESTE.equals(banco)) {
            throw new IllegalStateException("Os testes só podem limpar " + BANCO_DE_TESTE + ", e não " + banco);
        }
        jdbc.execute("truncate table perfis_de_importacao, transacoes, regras, categorias, contas, usuarios");
        relogio.reiniciar();
    }

    /** Grava o usuário direto no banco, sem o custo do BCrypt. Não serve para testar login. */
    protected Usuario novoUsuario(String email) {
        return usuarios.saveAndFlush(new Usuario("Pessoa Fictícia", email, "hash-ficticio", relogio.instant()));
    }

    protected String tokenDe(Usuario usuario) {
        return tokens.emitir(usuario.getId()).valor();
    }

    protected String json(Map<String, ?> corpo) {
        return json.writeValueAsString(corpo);
    }

    protected MockHttpServletRequestBuilder requisicao(HttpMethod metodo, String rota, String token) {
        MockHttpServletRequestBuilder pedido = request(metodo, rota);
        return token == null ? pedido : pedido.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    protected MockHttpServletRequestBuilder requisicao(HttpMethod metodo, String rota, String token, Map<String, ?> corpo) {
        return requisicao(metodo, rota, token).contentType(MediaType.APPLICATION_JSON).content(json(corpo));
    }

    protected MockHttpServletResponse executar(MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido).andReturn().getResponse();
    }

    protected static String corpo(MockHttpServletResponse resposta) throws Exception {
        return resposta.getContentAsString(StandardCharsets.UTF_8);
    }

    protected static Map<String, List<String>> cabecalhos(MockHttpServletResponse resposta) {
        Map<String, List<String>> todos = new TreeMap<>();
        resposta.getHeaderNames().forEach(nome -> todos.put(nome, resposta.getHeaders(nome)));
        return todos;
    }

    /** Dispara a mesma ação em várias threads ao mesmo tempo e devolve os status em ordem crescente. */
    protected static List<Integer> statusEmParalelo(int vezes, Callable<Integer> acao) throws Exception {
        CyclicBarrier largada = new CyclicBarrier(vezes);
        try (ExecutorService executor = Executors.newFixedThreadPool(vezes)) {
            List<Future<Integer>> futuros = new ArrayList<>();
            for (int i = 0; i < vezes; i++) {
                futuros.add(executor.submit(() -> {
                    largada.await(10, TimeUnit.SECONDS);
                    return acao.call();
                }));
            }
            List<Integer> status = new ArrayList<>();
            for (Future<Integer> futuro : futuros) {
                status.add(futuro.get(30, TimeUnit.SECONDS));
            }
            return status.stream().sorted().toList();
        }
    }

    /**
     * Força a ordem de uma corrida: a primeira operação roda em uma transação que só é confirmada depois que o
     * PostgreSQL mostra a segunda bloqueada por ela. Falha se a segunda terminar sem precisar esperar.
     */
    protected MockHttpServletResponse disputar(Runnable primeira, Callable<MockHttpServletResponse> segunda)
            throws Exception {
        return disputar(primeira, segunda, () -> { });
    }

    /** Como o anterior, com uma ação extra enquanto a segunda está bloqueada. */
    protected MockHttpServletResponse disputar(Runnable primeira, Callable<MockHttpServletResponse> segunda,
            Runnable duranteOBloqueio) throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<MockHttpServletResponse> resposta =
                    new TransactionTemplate(gerenciadorDeTransacoes).execute(transacao -> {
                        primeira.run();
                        Future<MockHttpServletResponse> pedido = executor.submit(segunda);
                        // Na mesma thread, porque a consulta precisa usar a conexão desta transação.
                        await().pollInSameThread().pollDelay(Duration.ZERO).pollInterval(Duration.ofMillis(5))
                                .atMost(Duration.ofSeconds(10))
                                .until(() -> pedido.isDone() || !bloqueadosPorEstaTransacao().isEmpty());
                        assertThat(pedido).as("a segunda operação deveria esperar pela primeira").isNotDone();
                        duranteOBloqueio.run();
                        return pedido;
                    });
            return resposta.get(10, TimeUnit.SECONDS);
        }
    }

    /** O contrário de disputar(): a segunda operação tem de responder com a transação da primeira ainda aberta. */
    protected MockHttpServletResponse responderDurante(Runnable primeira, Callable<MockHttpServletResponse> segunda)
            throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            return new TransactionTemplate(gerenciadorDeTransacoes).execute(transacao -> {
                primeira.run();
                try {
                    return executor.submit(segunda).get(20, TimeUnit.SECONDS);
                } catch (Exception erro) {
                    throw new AssertionError("a segunda operação deveria responder sem esperar pela primeira", erro);
                }
            });
        }
    }

    /** Usa pg_locks porque pg_stat_activity fica congelada na transação e não mostraria uma conexão nova. */
    protected List<Integer> bloqueadosPorEstaTransacao() {
        return jdbc.queryForList("select pid from pg_locks "
                + "where not granted and pg_backend_pid() = any(pg_blocking_pids(pid))", Integer.class);
    }
}
