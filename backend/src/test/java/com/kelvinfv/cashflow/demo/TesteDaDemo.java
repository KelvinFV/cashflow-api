package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.auth.Usuario;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;

/** Com o perfil demo. Todas as subclasses, e o VisitanteTest, usam o mesmo contexto do Spring. */
@ActiveProfiles("demo")
abstract class TesteDaDemo extends TesteComTransacoes {

    static final String VISITANTE = "/api/auth/visitante";

    /** Mais que a validade do token (1 h) e a folga juntas. */
    static final Duration ATE_VENCER = Duration.ofHours(2);

    record Sessao(long id, String email, String token) {
    }

    MockHttpServletResponse entrar() throws Exception {
        return executar(requisicao(POST, VISITANTE, null));
    }

    Sessao novaSessao() throws Exception {
        MockHttpServletResponse resposta = entrar();
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(201);
        return new Sessao(JsonPath.<Number>read(corpo(resposta), "$.usuario.id").longValue(),
                JsonPath.read(corpo(resposta), "$.usuario.email"), JsonPath.read(corpo(resposta), "$.token"));
    }

    /** Direto no banco e sem dados, para encher a demo sem demora. */
    List<Usuario> novosVisitantes(int quantidade) {
        return usuarios.saveAllAndFlush(IntStream.range(0, quantidade)
                .mapToObj(i -> Usuario.visitante(relogio.instant())).toList());
    }

    long visitantes() {
        return jdbc.queryForObject("select count(*) from usuarios where visitante", Long.class);
    }

    /** O relógio só anda para a frente, a partir de 10/03/2031. */
    void irPara(String instante) {
        relogio.avancar(Duration.between(relogio.instant(), Instant.parse(instante)));
    }

    String ler(String rota, String token) throws Exception {
        MockHttpServletResponse resposta = executar(requisicao(GET, rota, token));
        assertThat(resposta.getStatus()).as("%s %s", rota, corpo(resposta)).isEqualTo(200);
        return corpo(resposta);
    }
}
