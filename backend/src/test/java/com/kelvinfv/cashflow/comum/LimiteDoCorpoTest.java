package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN;
import static org.springframework.http.HttpHeaders.ORIGIN;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.ResultActions;

class LimiteDoCorpoTest extends TesteDeIntegracao {

    private static final String CADASTRO = "/api/auth/cadastro";
    private static final int LIMITE = 64 * 1024;

    /** Em /api/contas não há token: o 413 no lugar do 401 mostra que o limite vem antes da autenticação. */
    @ParameterizedTest
    @CsvSource({
        "POST, /api/auth/cadastro, application/json, true",
        "POST, /api/auth/cadastro, application/json, false",
        "POST, /api/auth/cadastro, multipart/form-data;boundary=x, true",
        "POST, /api/auth/cadastro, multipart/form-data;boundary=x, false",
        "POST, /api/contas, application/json, true",
        "POST, /api/contas, application/json, false",
        "PUT, /api/contas/1, application/x-www-form-urlencoded, false"
    })
    void deveDevolver413ComCorsAcimaDoLimite(
            String metodo, String rota, String tipo, boolean comContentLength) throws Exception {
        enviar(metodo, rota, tipo, LIMITE + 1, comContentLength)
                .andExpect(status().is(413))
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, ORIGEM_PERMITIDA))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.title").value("Conteúdo grande demais"))
                .andExpect(jsonPath("$.detail").value("O conteúdo enviado é grande demais."));

        assertThat(usuarios.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void deveAceitarCorpoExatamenteNoLimite(boolean comContentLength) throws Exception {
        enviar("POST", CADASTRO, MediaType.APPLICATION_JSON_VALUE, LIMITE, comContentLength)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario.nome").value("Ana Fictícia"));

        assertThat(usuarios.count()).isEqualTo(1);
    }

    /** Cadastro válido, completado com espaços até o tamanho pedido. */
    private ResultActions enviar(
            String metodo, String rota, String tipo, int tamanho, boolean comContentLength) throws Exception {
        String cadastro = json(Map.of("nome", "Ana Fictícia", "email", "ana@exemplo.test", "senha", "senha-ficticia-1"));
        int falta = tamanho - cadastro.getBytes(StandardCharsets.UTF_8).length;
        byte[] corpo = (cadastro + " ".repeat(falta)).getBytes(StandardCharsets.UTF_8);
        assertThat(corpo).hasSize(tamanho);

        return mvc.perform(contexto -> {
            // O MockHttpServletRequest sempre informa o tamanho; -1 é o que o servidor devolve no envio chunked.
            MockHttpServletRequest pedido = new MockHttpServletRequest(contexto, metodo, rota) {
                @Override
                public int getContentLength() {
                    return comContentLength ? super.getContentLength() : -1;
                }

                @Override
                public long getContentLengthLong() {
                    return getContentLength();
                }
            };
            pedido.setContentType(tipo);
            pedido.setContent(corpo);
            pedido.addHeader(ORIGIN, ORIGEM_PERMITIDA);
            return pedido;
        });
    }
}
