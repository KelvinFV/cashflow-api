package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD;
import static org.springframework.http.HttpHeaders.ORIGIN;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.OPTIONS;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class CorsTest extends TesteDeIntegracao {

    private static final String CONTAS = "/api/contas";

    @ParameterizedTest
    @ValueSource(strings = {ORIGEM_PERMITIDA, "http://localhost:5173"})
    void deveAceitarOrigemPermitida(String origem) throws Exception {
        String token = tokenDe(novoUsuario("ana@exemplo.test"));

        mvc.perform(requisicao(GET, CONTAS, token).header(ORIGIN, origem))
                .andExpect(status().isOk())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, origem))
                .andExpect(header().string(ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Location")));
    }

    /** Sem o cabeçalho de CORS no 401, o navegador esconderia do frontend que a sessão expirou. */
    @Test
    void deveEnviarCabecalhoDeCorsTambemNos401() throws Exception {
        mvc.perform(requisicao(GET, CONTAS, null).header(ORIGIN, ORIGEM_PERMITIDA))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, ORIGEM_PERMITIDA));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://malicioso.test", "http://app.exemplo.test", ORIGEM_PERMITIDA + ".malicioso.test", "null"})
    void deveRecusarOutraOrigemSemExecutarOPedido(String origem) throws Exception {
        recusada(mvc.perform(requisicao(POST, "/api/auth/cadastro", null,
                Map.of("nome", "Ana", "email", "ana@exemplo.test", "senha", "senha-ficticia-1"))
                .header(ORIGIN, origem)));

        assertThat(usuarios.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PUT", "DELETE"})
    void deveAceitarPreflightSemToken(String metodo) throws Exception {
        preflight(ORIGEM_PERMITIDA, metodo)
                .andExpect(status().isOk())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, ORIGEM_PERMITIDA))
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_METHODS, containsString(metodo)))
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_HEADERS, containsString("authorization")))
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_HEADERS, containsString("content-type")));
    }

    @Test
    void deveRecusarPreflightDeOutraOrigemOuDeMetodoNaoPermitido() throws Exception {
        recusada(preflight("https://malicioso.test", "GET"));
        recusada(preflight(ORIGEM_PERMITIDA, "PATCH"));
    }

    private ResultActions preflight(String origem, String metodo) throws Exception {
        return mvc.perform(requisicao(OPTIONS, CONTAS, null)
                .header(ORIGIN, origem)
                .header(ACCESS_CONTROL_REQUEST_METHOD, metodo)
                .header(ACCESS_CONTROL_REQUEST_HEADERS, "authorization,content-type"));
    }

    private static void recusada(ResultActions resposta) throws Exception {
        resposta.andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Acesso negado"));
    }
}
