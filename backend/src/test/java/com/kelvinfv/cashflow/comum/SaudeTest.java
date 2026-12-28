package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;

/** A resposta em si está em LimitePorHttpTest. */
class SaudeTest extends TesteDeIntegracao {

    @Autowired
    private HikariDataSource conexoes;

    /** Com todas as conexões ocupadas, quem precisasse do banco esperaria 30 s por uma. */
    @Test
    void deveResponderSemUsarOBanco() throws Exception {
        List<Connection> ocupadas = new ArrayList<>();
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            for (int i = 0; i < conexoes.getMaximumPoolSize(); i++) {
                ocupadas.add(conexoes.getConnection());
            }

            MockHttpServletResponse resposta = executor.submit(() -> executar(requisicao(GET, "/api/saude", null)
                    .header(HttpHeaders.ORIGIN, ORIGEM_PERMITIDA))).get(5, TimeUnit.SECONDS);

            assertThat(resposta.getStatus()).isEqualTo(200);
            assertThat(resposta.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEqualTo(ORIGEM_PERMITIDA);
            assertThat(conexoes.getHikariPoolMXBean().getThreadsAwaitingConnection()).isZero();
        } finally {
            for (Connection conexao : ocupadas) {
                conexao.close();
            }
        }
    }

    /** Só a leitura é liberada sem token. */
    @Test
    void deveExigirTokenNosOutrosMetodos() throws Exception {
        for (HttpMethod metodo : List.of(POST, PUT, DELETE)) {
            assertThat(executar(requisicao(metodo, "/api/saude", null)).getStatus()).isEqualTo(401);
        }
    }
}
