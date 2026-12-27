package com.kelvinfv.cashflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(OutputCaptureExtension.class)
class CadastroTest extends TesteDeIntegracao {

    private static final String ROTA = "/api/auth/cadastro";
    private static final String SENHA = "senha-ficticia-1";

    @Autowired
    private PlatformTransactionManager transacoes;

    @Test
    void deveDevolver201ComTokenEUsuario() throws Exception {
        MockHttpServletResponse resposta = cadastrar("Ana Fictícia", "ana@exemplo.test", SENHA)
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiraEm").value("2031-03-10T13:00:00Z"))
                .andExpect(jsonPath("$.usuario.id").isNumber())
                .andExpect(jsonPath("$.usuario.nome").value("Ana Fictícia"))
                .andExpect(jsonPath("$.usuario.email").value("ana@exemplo.test"))
                .andReturn().getResponse();

        String token = JsonPath.read(corpo(resposta), "$.token");
        mvc.perform(requisicao(GET, "/api/auth/eu", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Ana Fictícia"))
                .andExpect(jsonPath("$.email").value("ana@exemplo.test"));
        assertThat(usuarios.findAll()).singleElement()
                .extracting(Usuario::getCriadoEm).isEqualTo(Instant.parse("2031-03-10T12:00:00.123456Z"));
    }

    @Test
    void nuncaDeveDevolverSenhaNemHash() throws Exception {
        MockHttpServletResponse cadastro = cadastrar("Ana", "ana@exemplo.test", SENHA)
                .andExpect(status().isCreated()).andReturn().getResponse();
        MockHttpServletResponse login = executar(requisicao(POST, "/api/auth/login", null,
                Map.of("email", "ana@exemplo.test", "senha", SENHA)));
        assertThat(login.getStatus()).isEqualTo(200);
        String token = JsonPath.read(corpo(login), "$.token");
        MockHttpServletResponse eu = executar(requisicao(GET, "/api/auth/eu", token));
        assertThat(eu.getStatus()).isEqualTo(200);

        String hash = usuarios.buscarPorEmail("ana@exemplo.test").orElseThrow().getSenhaHash();
        assertThat(hash).startsWith("$2").doesNotContain(SENHA);
        for (MockHttpServletResponse resposta : new MockHttpServletResponse[] {cadastro, login, eu}) {
            assertThat(corpo(resposta)).doesNotContain(hash).doesNotContain(SENHA)
                    .doesNotContainIgnoringCase("senha").doesNotContainIgnoringCase("hash");
        }
    }

    @Test
    void deveNormalizarEmailENome() throws Exception {
        cadastrar("  Ana  ", "  ANA.Silva@Exemplo.TEST ", SENHA)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.nome").value("Ana"))
                .andExpect(jsonPath("$.usuario.email").value("ana.silva@exemplo.test"));

        assertThat(usuarios.findAll()).singleElement()
                .extracting(Usuario::getEmail).isEqualTo("ana.silva@exemplo.test");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ana@exemplo.test", "ANA@Exemplo.Test", " ana@exemplo.test "})
    void deveDevolver409QuandoEmailJaExiste(String repetido) throws Exception {
        cadastrar("Ana", "ana@exemplo.test", SENHA).andExpect(status().isCreated());

        cadastrar("Outra", repetido, "outra-senha-1")
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflito"))
                .andExpect(jsonPath("$.detail").value("Já existe um cadastro com este e-mail."));

        assertThat(usuarios.findAll()).singleElement().extracting(Usuario::getNome).isEqualTo("Ana");
    }

    /** O outro cadastro ainda não foi confirmado: a checagem inicial não o vê e quem decide é o índice único. */
    @Test
    void deveDevolver409SemEmailNoLogQuandoPerdeACorridaNoIndiceUnico(CapturedOutput log) throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<MockHttpServletResponse> perdedor = new TransactionTemplate(transacoes).execute(transacao -> {
                jdbc.update("insert into usuarios (nome, email, senha_hash, criado_em) values (?, ?, ?, ?)",
                        "Vencedora", "ana@exemplo.test", "hash-ficticio", Timestamp.from(relogio.instant()));
                Future<MockHttpServletResponse> pedido = executor.submit(
                        () -> cadastrar("Perdedora", "ANA@exemplo.test", SENHA).andReturn().getResponse());
                esperarAlguemBloqueadoPorEstaTransacao();
                return pedido;
            });

            MockHttpServletResponse resposta = perdedor.get(10, TimeUnit.SECONDS);
            assertThat(resposta.getStatus()).isEqualTo(409);
            assertThat(corpo(resposta)).contains("Já existe um cadastro com este e-mail.");
        }
        assertThat(usuarios.findAll()).singleElement().extracting(Usuario::getNome).isEqualTo("Vencedora");
        // O nome do índice prova que o erro foi registrado; o valor repetido não pode ir junto.
        assertThat(log.getAll()).contains("uk_usuarios_email").doesNotContainIgnoringCase("ana@exemplo.test");
    }

    @Test
    void deveCriarSoUmQuandoCadastrosSaoSimultaneos() throws Exception {
        assertThat(statusEmParalelo(4, () -> cadastrar("Ana", "ana@exemplo.test", SENHA)
                .andReturn().getResponse().getStatus())).containsExactly(201, 409, 409, 409);
        assertThat(usuarios.count()).isEqualTo(1);
    }

    @Test
    void deveExigirSenhaDeNoMinimo8Caracteres() throws Exception {
        cadastrar("Ana", "ana@exemplo.test", "1234567")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros", hasSize(1)))
                .andExpect(jsonPath("$.erros[0].campo").value("senha"))
                .andExpect(jsonPath("$.erros[0].mensagem").value("A senha precisa ter no mínimo 8 caracteres."));
        assertThat(usuarios.count()).isZero();

        cadastrar("Ana", "ana@exemplo.test", "12345678").andExpect(status().isCreated());
    }

    @Test
    void deveAceitarSenhaDe72Bytes() throws Exception {
        String ascii = "a".repeat(72);
        String acentuada = "é".repeat(36);
        assertThat(acentuada.getBytes(StandardCharsets.UTF_8)).hasSize(72);

        cadastrar("Ana", "ana@exemplo.test", ascii).andExpect(status().isCreated());
        cadastrar("Bia", "bia@exemplo.test", acentuada).andExpect(status().isCreated());

        mvc.perform(requisicao(POST, "/api/auth/login", null,
                Map.of("email", "bia@exemplo.test", "senha", acentuada))).andExpect(status().isOk());
    }

    @Test
    void deveRecusarSenhaDe73Bytes() throws Exception {
        String acentuada = "é".repeat(36) + "a";
        assertThat(acentuada).hasSize(37);
        assertThat(acentuada.getBytes(StandardCharsets.UTF_8)).hasSize(73);

        for (String senha : new String[] {"a".repeat(73), acentuada}) {
            cadastrar("Ana", "ana@exemplo.test", senha)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.erros", hasSize(1)))
                    .andExpect(jsonPath("$.erros[0].campo").value("senha"));
        }
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void deveRecusarCaractereNulNoNome() throws Exception {
        cadastrar("Ana\u0000Silva", "ana@exemplo.test", SENHA)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros", hasSize(1)))
                .andExpect(jsonPath("$.erros[0].campo").value("nome"))
                .andExpect(jsonPath("$.erros[0].mensagem").value("O nome contém caracteres inválidos."));
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void deveListarTodosOsCamposInvalidos() throws Exception {
        cadastrar(" ", "sem-arroba", "12345678")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", containsInAnyOrder("nome", "email")));
    }

    private ResultActions cadastrar(String nome, String email, String senha) throws Exception {
        return mvc.perform(requisicao(POST, ROTA, null, Map.of("nome", nome, "email", email, "senha", senha)));
    }

    private void esperarAlguemBloqueadoPorEstaTransacao() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < limite) {
            Integer bloqueados = jdbc.queryForObject("select count(*) from pg_locks where not granted "
                    + "and locktype = 'transactionid' and transactionid = pg_current_xact_id()::xid", Integer.class);
            if (bloqueados != null && bloqueados > 0) {
                return;
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException erro) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(erro);
            }
        }
        throw new AssertionError("O cadastro concorrente não chegou a esperar pelo índice único");
    }
}
