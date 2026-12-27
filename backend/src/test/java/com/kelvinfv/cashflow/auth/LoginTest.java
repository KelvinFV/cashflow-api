package com.kelvinfv.cashflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;

class LoginTest extends TesteDeIntegracao {

    private static final String EMAIL = "ana@exemplo.test";

    @Autowired
    private PasswordEncoder encoder;

    @Test
    void deveEntrarMesmoComEmailEmMaiusculasEComEspacos() throws Exception {
        Usuario ana = usuarioComSenha("senha-ficticia-1");

        mvc.perform(requisicao(POST, "/api/auth/login", null,
                        Map.of("email", " ANA@Exemplo.Test ", "senha", "senha-ficticia-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiraEm").value("2031-03-10T13:00:00Z"))
                .andExpect(jsonPath("$.usuario.id").value(ana.getId()))
                .andExpect(jsonPath("$.usuario.email").value(EMAIL));
    }

    @Test
    void deveResponderIgualParaSenhaErradaEEmailInexistente() throws Exception {
        usuarioComSenha("senha-ficticia-1");

        MockHttpServletResponse senhaErrada = entrar(EMAIL, "senha-errada-1");
        MockHttpServletResponse semCadastro = entrar("ninguem@exemplo.test", "senha-errada-1");

        assertThat(senhaErrada.getStatus()).isEqualTo(401);
        assertThat(senhaErrada.getContentType()).startsWith("application/problem+json");
        assertThat(corpo(senhaErrada)).contains("E-mail ou senha inválidos.");
        assertThat(semCadastro.getStatus()).isEqualTo(senhaErrada.getStatus());
        assertThat(corpo(semCadastro)).isEqualTo(corpo(senhaErrada));
        assertThat(cabecalhos(semCadastro)).isEqualTo(cabecalhos(senhaErrada));
    }

    /** O BCrypt só olha os 72 primeiros bytes: sem a checagem, esta senha errada seria aceita. */
    @Test
    void deveRecusarSenhaAcimaDe72BytesMesmoComInicioCorreto() throws Exception {
        String correta = "a".repeat(72);
        usuarioComSenha(correta);

        MockHttpServletResponse longa = entrar(EMAIL, correta + "b");

        assertThat(entrar(EMAIL, correta).getStatus()).isEqualTo(200);
        assertThat(longa.getStatus()).isEqualTo(401);
        assertThat(corpo(longa)).isEqualTo(corpo(entrar(EMAIL, "senha-errada-1")));
    }

    private Usuario usuarioComSenha(String senha) {
        return usuarios.saveAndFlush(new Usuario("Ana", EMAIL, encoder.encode(senha), relogio.instant()));
    }

    private MockHttpServletResponse entrar(String email, String senha) throws Exception {
        return executar(requisicao(POST, "/api/auth/login", null, Map.of("email", email, "senha", senha)));
    }
}
