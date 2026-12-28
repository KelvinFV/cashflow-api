package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * O Tomcat pode ser configurado para trocar o endereço da conexão pelo de X-Forwarded-For, e o MockMvc não mostraria
 * isso. A anotação é igual à do EnvioPorHttpTest, para os dois usarem o mesmo contexto.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = "cashflow.cors.origens=" + TesteDeIntegracao.ORIGEM_PERMITIDA)
class LimiteComTomcatTest extends TesteDeIntegracao {

    @LocalServerPort
    private int porta;

    @Test
    void naoDeveGanharTentativasForjandoOEndereco() throws Exception {
        try (HttpClient http = HttpClient.newHttpClient()) {
            for (int i = 0; i < 10; i++) {
                assertThat(errarASenha(http, "192.0.2." + i).statusCode()).isEqualTo(401);
            }

            HttpResponse<String> bloqueado = errarASenha(http, "192.0.2.77");

            assertThat(bloqueado.statusCode()).isEqualTo(429);
            assertThat(bloqueado.headers().firstValue("Retry-After")).contains("900");
            assertThat(bloqueado.headers().firstValue("Access-Control-Expose-Headers").orElse(""))
                    .contains("Retry-After");
        }
    }

    private HttpResponse<String> errarASenha(HttpClient http, String forjado) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + porta + "/api/auth/login"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json").header("Origin", ORIGEM_PERMITIDA)
                .header("X-Forwarded-For", forjado).header("X-Forwarded-Proto", "https")
                .header("Forwarded", "for=" + forjado).header("CF-Connecting-IP", forjado)
                .POST(BodyPublishers.ofString(json(Map.of("email", "ana@exemplo.test", "senha", "errada"))))
                .build(), BodyHandlers.ofString());
    }
}
