package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import com.kelvinfv.cashflow.auth.AuthController;
import com.kelvinfv.cashflow.auth.AuthService;
import com.kelvinfv.cashflow.auth.GravacaoDeUsuario;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.comum.TratadorDeErros;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * O controller, o service e o tratador de erros de verdade, montados à mão para usar outra configuração de limites sem
 * criar outro contexto do Spring: por e-mail 3, por IP 6 e global 12, em 10 minutos. O codificador de senhas conta os
 * cálculos, que são o que o bloqueio precisa evitar.
 */
class LimitesNaApiTest extends TesteDeIntegracao {

    private static final String CABECALHO = "CF-Connecting-IP";
    private static final String PROXY = "10.0.0.9";
    private static final String CASA = "203.0.113.5";
    private static final String RUA = "198.51.100.7";
    private static final String ANA = "ana@exemplo.test";
    private static final String CERTA = "senha-ficticia-1";
    private static final String ERRADA = "senha-errada";

    private final AtomicInteger calculos = new AtomicInteger();

    /** Rápido e sem segredo nenhum: aqui só importa quantas vezes é chamado. */
    private final PasswordEncoder contador = new PasswordEncoder() {
        @Override
        public String encode(CharSequence senha) {
            calculos.incrementAndGet();
            return "hash de " + senha;
        }

        @Override
        public boolean matches(CharSequence senha, String hash) {
            calculos.incrementAndGet();
            return hash.equals("hash de " + senha);
        }
    };

    @Autowired
    private GravacaoDeUsuario gravacao;

    private MockMvc api;

    @BeforeEach
    void montarApi() {
        usuarios.saveAndFlush(new Usuario("Ana", ANA, "hash de " + CERTA, relogio.instant()));
        usarCabecalho(CABECALHO);
    }

    private void usarCabecalho(String cabecalho) {
        montar(cabecalho, 6);
    }

    private void montar(String cabecalho, int porIp) {
        LimitesProperties valores = new LimitesProperties(cabecalho,
                new LimitesProperties.Login(limite(3), limite(porIp), limite(12)),
                new LimitesProperties.PorIp(limite(2), limite(4)),
                new LimitesProperties.Visitante(limite(2), limite(2), limite(4)), limite(100));
        AuthService service = new AuthService(usuarios, gravacao, contador, tokens, relogio);
        api = MockMvcBuilders.standaloneSetup(new AuthController(service, new LimitesDeAcesso(valores, relogio),
                new OrigemDoPedido(valores))).setControllerAdvice(new TratadorDeErros()).build();
        calculos.set(0);
    }

    @Test
    void deveContarJuntoOMesmoEmailComMaiusculasEEspacos() throws Exception {
        assertThat(entrar(ANA, ERRADA, CASA).getStatus()).isEqualTo(401);
        assertThat(entrar("  ANA@Exemplo.Test ", ERRADA, CASA).getStatus()).isEqualTo(401);
        assertThat(entrar("Ana@EXEMPLO.test\t", ERRADA, CASA).getStatus()).isEqualTo(401);

        assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(429);
        assertThat(entrar(" ana@exemplo.TEST", CERTA, CASA).getStatus()).isEqualTo(429);
    }

    /** Cada login certo também é um cálculo de senha. */
    @Test
    void deveContarOLoginCertoNoLimitePorIp() throws Exception {
        for (int i = 0; i < 6; i++) {
            assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(200);
        }

        MockHttpServletResponse existe = entrar(ANA, CERTA, CASA);
        assertThat(existe.getStatus()).isEqualTo(429);
        assertThat(corpo(entrar("ninguem@exemplo.test", CERTA, CASA))).isEqualTo(corpo(existe));
        assertThat(calculos).hasValue(6);
        assertThat(entrar(ANA, CERTA, RUA).getStatus()).isEqualTo(200);
    }

    /** No limite por e-mail, o login certo nem gasta tentativa nem perdoa as que já foram gastas. */
    @Test
    void naoDeveContarLoginCertoComoSenhaErrada() throws Exception {
        montar(CABECALHO, 100);
        for (int i = 0; i < 30; i++) {
            assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(200);
        }
        assertThat(entrar(ANA, ERRADA, CASA).getStatus()).isEqualTo(401);
        assertThat(entrar(ANA, ERRADA, CASA).getStatus()).isEqualTo(401);
        assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(200);
        assertThat(entrar(ANA, ERRADA, CASA).getStatus()).isEqualTo(401);
        assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(429);
    }

    /** Um pedido inválido não chega a tentar a senha. */
    @Test
    void naoDeveContarPedidoInvalido() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(entrar("isto não é um e-mail", ERRADA, CASA).getStatus()).isEqualTo(400);
            assertThat(cadastrar("nova@exemplo.test", "curta", CASA).getStatus()).isEqualTo(400);
        }
        assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(200);
        assertThat(cadastrar("nova@exemplo.test", CERTA, CASA).getStatus()).isEqualTo(201);
    }

    /** Quem esperar o que o cabeçalho pede entra; um segundo antes, ainda não. Insistir não aumenta a espera. */
    @Test
    void deveLiberarExatamenteQuandoORetryAfterDiz() throws Exception {
        errar(3, ANA, CASA);
        relogio.avancar(Duration.ofMillis(1_500));

        MockHttpServletResponse bloqueado = entrar(ANA, CERTA, CASA);
        assertThat(bloqueado.getStatus()).isEqualTo(429);
        assertThat(bloqueado.getHeader(HttpHeaders.RETRY_AFTER)).as("598,5 s, para cima").isEqualTo("599");

        relogio.avancar(Duration.ofSeconds(598));
        assertThat(entrar(ANA, CERTA, CASA).getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        relogio.avancar(Duration.ofSeconds(1));
        assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(200);
        // A janela nova começa do zero.
        errar(3, ANA, CASA);
        assertThat(entrar(ANA, CERTA, CASA).getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("600");
    }

    /** Bloqueado por dois limites, o Retry-After é o do que demora mais. */
    @Test
    void deveInformarAMaiorDasEsperas() throws Exception {
        errar(3, ANA, CASA);
        relogio.avancar(Duration.ofMinutes(4));
        errar(3, "bia@exemplo.test", CASA);

        assertThat(entrar("bia@exemplo.test", CERTA, CASA).getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("600");
        assertThat(entrar("caio@exemplo.test", CERTA, CASA).getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("360");
    }

    @Test
    void naoDeveCalcularSenhaDeQuemEstaBloqueadoNemMostrarSeOEmailExiste() throws Exception {
        errar(3, ANA, CASA);
        errar(3, "ninguem@exemplo.test", CASA);
        assertThat(calculos).hasValue(6);

        MockHttpServletResponse existe = entrar(ANA, CERTA, CASA);
        MockHttpServletResponse naoExiste = entrar("ninguem@exemplo.test", CERTA, CASA);

        assertThat(existe.getStatus()).isEqualTo(429);
        assertThat(corpo(existe)).isEqualTo(corpo(naoExiste)).doesNotContain(ANA, CASA);
        assertThat(cabecalhos(existe)).isEqualTo(cabecalhos(naoExiste));
        assertThat(calculos).as("nenhum cálculo a mais").hasValue(6);
    }

    @Test
    void naoDeveCadastrarNemCalcularSenhaDepoisDoLimite() throws Exception {
        assertThat(cadastrar("nova@exemplo.test", CERTA, CASA).getStatus()).isEqualTo(201);
        assertThat(cadastrar(ANA, CERTA, CASA).getStatus()).as("e-mail repetido também conta").isEqualTo(409);
        int antes = calculos.get();

        MockHttpServletResponse existe = cadastrar(ANA, CERTA, CASA);
        MockHttpServletResponse naoExiste = cadastrar("outra@exemplo.test", CERTA, CASA);

        assertThat(existe.getStatus()).isEqualTo(429);
        assertThat(corpo(existe)).isEqualTo(corpo(naoExiste));
        assertThat(cabecalhos(existe)).isEqualTo(cabecalhos(naoExiste));
        assertThat(calculos).hasValue(antes);
        assertThat(usuarios.count()).isEqualTo(2);
        assertThat(entrar(ANA, CERTA, CASA).getStatus()).as("o login tem limite próprio").isEqualTo(200);
    }

    @Test
    void deveSepararAsPessoasPeloCabecalhoConfiavel() throws Exception {
        errar(3, ANA, CASA);

        assertThat(entrar(ANA, CERTA, CASA).getStatus()).isEqualTo(429);
        assertThat(entrar(ANA, CERTA, RUA).getStatus()).isEqualTo(200);
    }

    /** O provedor entrega um /64 inteiro: trocar o fim do endereço não dá tentativas novas. */
    @Test
    void deveContarJuntoOsEnderecosIpv6DoMesmoPrefixo() throws Exception {
        errar(1, ANA, "2001:db8:1:2::1");
        errar(1, ANA, "2001:DB8:1:2:ffff:ffff:ffff:ffff");
        errar(1, ANA, "2001:0db8:0001:0002:0:0:0:3");

        assertThat(entrar(ANA, CERTA, "2001:db8:1:2:abcd::9").getStatus()).isEqualTo(429);
        assertThat(entrar(ANA, CERTA, "2001:db8:1:3::1").getStatus()).isEqualTo(200);
    }

    /** Todos parecem vir do proxy: contar por ele deixaria uma pessoa bloquear as outras. Só o global vale. */
    @ParameterizedTest
    @ValueSource(strings = {"ausente", "repetido", "invalido", "lista"})
    void deveUsarSoOTetoGlobalSemUmCabecalhoValido(String caso) throws Exception {
        for (int i = 0; i < 12; i++) {
            assertThat(executarNaApi(login(ANA, ERRADA, valores(caso))).getStatus()).as("tentativa " + i)
                    .isEqualTo(401);
        }

        MockHttpServletResponse bloqueado = executarNaApi(login("bia@exemplo.test", CERTA, valores(caso)));
        assertThat(bloqueado.getStatus()).isEqualTo(429);
        assertThat(entrar(ANA, CERTA, CASA).getStatus()).as("com o IP, o global não vale").isEqualTo(200);
        relogio.avancar(Duration.ofMinutes(10));
        assertThat(executarNaApi(login(ANA, CERTA, valores(caso))).getStatus()).isEqualTo(200);
    }

    /** Sem CABECALHO_DO_IP, nem o cabeçalho do proxy vale: qualquer cliente pode escrever os dois. */
    @ParameterizedTest
    @ValueSource(strings = {"X-Forwarded-For", "Forwarded", "X-Real-IP", CABECALHO})
    void deveIgnorarCabecalhoForjado(String forjado) throws Exception {
        usarCabecalho("");
        for (int i = 0; i < 3; i++) {
            assertThat(executarNaApi(login(ANA, ERRADA, List.of()).header(forjado, "192.0.2." + i)).getStatus())
                    .isEqualTo(401);
        }

        assertThat(executarNaApi(login(ANA, CERTA, List.of()).header(forjado, "192.0.2.77")).getStatus())
                .isEqualTo(429);
    }

    @Test
    void deveIgnorarXForwardedForQuandoOCabecalhoConfiavelEOutro() throws Exception {
        for (int i = 0; i < 3; i++) {
            executarNaApi(login(ANA, ERRADA, List.of(CASA)).header("X-Forwarded-For", "192.0.2." + i));
        }

        assertThat(executarNaApi(login(ANA, CERTA, List.of(CASA)).header("X-Forwarded-For", "192.0.2.77"))
                .getStatus()).isEqualTo(429);
    }

    @Test
    void naoDeveDeixarPassarMaisQueOLimiteComPedidosSimultaneos() throws Exception {
        List<Integer> status = statusEmParalelo(12, () -> entrar(ANA, ERRADA, CASA).getStatus());

        assertThat(Collections.frequency(status, 401)).isEqualTo(3);
        assertThat(Collections.frequency(status, 429)).isEqualTo(9);
        assertThat(calculos).hasValue(3);
    }

    /** Insistir bloqueado não gasta o teto global, que é de todos. */
    @Test
    void naoDeveGastarOTetoGlobalEnquantoEstaBloqueado() throws Exception {
        errar(3, ANA, CASA);
        for (int i = 0; i < 50; i++) {
            assertThat(entrar(ANA, ERRADA, CASA).getStatus()).isEqualTo(429);
        }

        assertThat(entrar(ANA, CERTA, RUA).getStatus()).isEqualTo(200);
    }

    private static List<String> valores(String caso) {
        return switch (caso) {
            case "ausente" -> List.of();
            case "repetido" -> List.of(CASA, CASA);
            case "lista" -> List.of(CASA + ", " + RUA);
            default -> List.of("cliente-1");
        };
    }

    private void errar(int vezes, String email, String ip) throws Exception {
        for (int i = 0; i < vezes; i++) {
            assertThat(entrar(email, ERRADA, ip).getStatus()).isEqualTo(401);
        }
    }

    private MockHttpServletResponse entrar(String email, String senha, String ip) throws Exception {
        return executarNaApi(login(email, senha, List.of(ip)));
    }

    private MockHttpServletRequestBuilder login(String email, String senha, List<String> ips) {
        return doProxy(requisicao(POST, "/api/auth/login", null, Map.of("email", email, "senha", senha)), ips);
    }

    private MockHttpServletResponse cadastrar(String email, String senha, String ip) throws Exception {
        return executarNaApi(doProxy(requisicao(POST, "/api/auth/cadastro", null,
                Map.of("nome", "Pessoa", "email", email, "senha", senha)), List.of(ip)));
    }

    private static MockHttpServletRequestBuilder doProxy(MockHttpServletRequestBuilder pedido, List<String> ips) {
        ips.forEach(ip -> pedido.header(CABECALHO, ip));
        return pedido.with(requisicao -> {
            requisicao.setRemoteAddr(PROXY);
            return requisicao;
        });
    }

    private MockHttpServletResponse executarNaApi(MockHttpServletRequestBuilder pedido) throws Exception {
        return api.perform(pedido).andReturn().getResponse();
    }

    private static Limite limite(int maximo) {
        return new Limite(maximo, Duration.ofMinutes(10));
    }
}
