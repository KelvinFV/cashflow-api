package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;

/** Com os limites de produção, que são também os dos testes. */
class LimitePorHttpTest extends TesteDeIntegracao {

    private static final String EMAIL = "ana@exemplo.test";
    private static final String SENHA = "senha-ficticia-1";

    @Test
    void deveBloquearOLoginDepoisDeDezSenhasErradasSemRevelarSeOEmailExiste() throws Exception {
        assertThat(cadastrar(EMAIL).getStatus()).isEqualTo(201);
        for (int i = 0; i < 10; i++) {
            assertThat(entrar(EMAIL, "senha-errada").getStatus()).isEqualTo(401);
            assertThat(entrar("ninguem@exemplo.test", "senha-errada").getStatus()).isEqualTo(401);
        }

        MockHttpServletResponse bloqueado = entrar(EMAIL, SENHA);
        MockHttpServletResponse semCadastro = entrar("ninguem@exemplo.test", SENHA);

        assertThat(bloqueado.getStatus()).isEqualTo(429);
        assertThat(bloqueado.getContentType()).startsWith("application/problem+json");
        assertThat(corpo(bloqueado)).contains("Muitas tentativas em pouco tempo.");
        assertThat(bloqueado.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("900");
        assertThat(bloqueado.getHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS)).contains("Retry-After");
        assertThat(corpo(semCadastro)).isEqualTo(corpo(bloqueado));
        assertThat(cabecalhos(semCadastro)).isEqualTo(cabecalhos(bloqueado));

        relogio.avancar(Duration.ofMinutes(15));
        assertThat(entrar(EMAIL, SENHA).getStatus()).isEqualTo(200);
    }

    @Test
    void deveLimitarOsCadastrosPorEndereco() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(cadastrar("pessoa" + i + "@exemplo.test").getStatus()).isEqualTo(201);
        }

        assertThat(cadastrar("mais-uma@exemplo.test").getStatus()).isEqualTo(429);
        assertThat(usuarios.count()).isEqualTo(5);
    }

    @Test
    void deveLimitarOsPedidosDeCadaUsuarioComRetryAfter() throws Exception {
        String token = tokenDe(novoUsuario(EMAIL));
        for (int i = 0; i < 240; i++) {
            assertThat(executar(requisicao(GET, "/api/auth/eu", token)).getStatus()).isEqualTo(200);
        }

        MockHttpServletResponse excesso = executar(requisicao(GET, "/api/contas", token)
                .header(HttpHeaders.ORIGIN, ORIGEM_PERMITIDA));

        assertThat(excesso.getStatus()).isEqualTo(429);
        assertThat(excesso.getContentType()).startsWith("application/problem+json");
        assertThat(excesso.getHeader(HttpHeaders.RETRY_AFTER)).isEqualTo("60");
        assertThat(excesso.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEqualTo(ORIGEM_PERMITIDA);
        String outro = tokenDe(novoUsuario("bia@exemplo.test"));
        assertThat(executar(requisicao(GET, "/api/contas", outro)).getStatus()).isEqualTo(200);
        relogio.avancar(Duration.ofMinutes(1));
        assertThat(executar(requisicao(GET, "/api/contas", token)).getStatus()).isEqualTo(200);
    }

    @Test
    void deveResponderASaudeSemToken() throws Exception {
        MockHttpServletResponse resposta = executar(requisicao(GET, "/api/saude", null));

        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(corpo(resposta)).isEqualTo("{\"status\":\"ok\"}");
    }

    private MockHttpServletResponse cadastrar(String email) throws Exception {
        return executar(requisicao(POST, "/api/auth/cadastro", null,
                Map.of("nome", "Ana", "email", email, "senha", SENHA)));
    }

    private MockHttpServletResponse entrar(String email, String senha) throws Exception {
        return executar(requisicao(POST, "/api/auth/login", null, Map.of("email", email, "senha", senha))
                .header(HttpHeaders.ORIGIN, ORIGEM_PERMITIDA));
    }
}
