package com.kelvinfv.cashflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.util.Map;
import java.util.concurrent.Semaphore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/** Com as duas vagas do BCrypt ocupadas pelo teste. */
class SenhasOcupadasTest extends TesteDeIntegracao {

    private static final String SENHA = "senha-ficticia-1";

    @Autowired
    private PasswordEncoder senhas;

    @Test
    void deveDevolver503NoLoginENoCadastroSemRevelarSeOEmailExiste() throws Exception {
        assertThat(cadastrar("ana@exemplo.test").getStatus()).isEqualTo(201);
        Semaphore vagas = (Semaphore) ReflectionTestUtils.getField(senhas, "vagas");
        assertThat(vagas.availablePermits()).isEqualTo(2);
        vagas.acquire(2);
        try {
            MockHttpServletResponse existe = entrar("ana@exemplo.test");
            MockHttpServletResponse naoExiste = entrar("ninguem@exemplo.test");
            MockHttpServletResponse cadastro = cadastrar("bia@exemplo.test");

            for (MockHttpServletResponse resposta : new MockHttpServletResponse[] {existe, cadastro}) {
                assertThat(resposta.getStatus()).isEqualTo(503);
                assertThat(resposta.getContentType()).startsWith("application/problem+json");
                assertThat(corpo(resposta)).contains("Muita gente entrando ao mesmo tempo.");
            }
            assertThat(corpo(naoExiste)).isEqualTo(corpo(existe));
            assertThat(cabecalhos(naoExiste)).isEqualTo(cabecalhos(existe));
            assertThat(usuarios.count()).isEqualTo(1);
        } finally {
            vagas.release(2);
        }
        assertThat(entrar("ana@exemplo.test").getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse entrar(String email) throws Exception {
        return executar(requisicao(POST, "/api/auth/login", null, Map.of("email", email, "senha", SENHA)));
    }

    private MockHttpServletResponse cadastrar(String email) throws Exception {
        return executar(requisicao(POST, "/api/auth/cadastro", null,
                Map.of("nome", "Pessoa", "email", email, "senha", SENHA)));
    }
}
