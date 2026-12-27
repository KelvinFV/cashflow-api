package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Part;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class ErrosTest extends TesteDeIntegracao {

    private static final String CONTAS = "/api/contas";

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rotas;

    private String token;

    @BeforeEach
    void criarUsuario() {
        token = tokenDe(novoUsuario("ana@exemplo.test"));
    }

    @Test
    void deveListarErrosDeValidacaoPorCampo() throws Exception {
        problema(mvc.perform(requisicao(POST, CONTAS, token, Map.of("nome", "  "))), 400, "Requisição inválida")
                .andExpect(jsonPath("$.detail").value("Um ou mais campos são inválidos."))
                .andExpect(jsonPath("$.erros[*].campo", contains("nome", "tipo")))
                .andExpect(jsonPath("$.erros[0].mensagem").value("Informe o nome da conta."))
                .andExpect(jsonPath("$.erros[1].mensagem")
                        .value("Informe o tipo da conta: CORRENTE, CARTAO ou CARTEIRA."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"nome\": \"Banco\",", "isto não é json", "", "[]"})
    void deveRecusarJsonMalformado(String corpo) throws Exception {
        problema(enviar(corpo), 400, "Requisição inválida")
                .andExpect(jsonPath("$.detail").value("O corpo da requisição está ausente ou malformado."))
                .andExpect(jsonPath("$.erros").doesNotExist());
    }

    /** Números também são recusados, senão 0 viraria CORRENTE pela posição no enum. */
    @ParameterizedTest
    @ValueSource(strings = {"\"POUPANCA\"", "\"corrente\"", "0", "\"0\""})
    void deveRecusarEnumInvalidoListandoOsAceitos(String tipo) throws Exception {
        problema(enviar("{\"nome\": \"Banco\", \"tipo\": " + tipo + "}"), 400, "Requisição inválida")
                .andExpect(jsonPath("$.erros[*].campo", contains("tipo")))
                .andExpect(jsonPath("$.erros[0].mensagem")
                        .value("Valor inválido. Valores aceitos: CORRENTE, CARTAO, CARTEIRA."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1.5", "99999999999999999999"})
    void deveRecusarIdNaoNumerico(String id) throws Exception {
        problema(mvc.perform(requisicao(GET, CONTAS + "/" + id, token)), 400, "Requisição inválida")
                .andExpect(jsonPath("$.detail").value("O valor do parâmetro 'id' é inválido."));
    }

    @Test
    void deveDevolver405ComCabecalhoAllow() throws Exception {
        problema(mvc.perform(requisicao(DELETE, CONTAS, token)), 405, "Método não permitido")
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(header().string("Allow", containsString("POST")));
    }

    @Test
    void deveDevolver415QuandoOCorpoNaoEJson() throws Exception {
        problema(mvc.perform(requisicao(POST, CONTAS, token).contentType(MediaType.TEXT_PLAIN).content("Banco")),
                415, "Tipo de conteúdo não aceito")
                .andExpect(jsonPath("$.detail")
                        .value("O tipo de conteúdo enviado não é aceito. Use application/json."));
    }

    /** Como no Tomcat, getParts() falha: o corpo já foi lido pelo LimiteDoCorpo ou falta o boundary. */
    @ParameterizedTest
    @ValueSource(strings = {"multipart/form-data;boundary=x", "multipart/form-data", "multipart/mixed"})
    void deveDevolver415QuandoOCorpoEMultipart(String tipo) throws Exception {
        problema(mvc.perform(contexto -> {
            MockHttpServletRequest pedido = new MockHttpServletRequest(contexto, "POST", CONTAS) {
                @Override
                public Collection<Part> getParts() throws ServletException {
                    throw new ServletException("multipart ilegível");
                }
            };
            pedido.setContentType(tipo);
            pedido.setContent("--x\r\n\r\n--x--".getBytes(StandardCharsets.UTF_8));
            pedido.addHeader("Authorization", "Bearer " + token);
            return pedido;
        }), 415, "Tipo de conteúdo não aceito");
    }

    @Test
    void deveDevolver404QuandoARotaNaoExiste() throws Exception {
        problema(mvc.perform(requisicao(GET, "/api/rota-que-nao-existe", token)), 404, "Não encontrado")
                .andExpect(jsonPath("$.detail").value("Recurso não encontrado."));
    }

    /** A rota que falha é registrada só durante o teste, sem tocar no código de produção. */
    @Test
    void deveDevolver500SemDetalhesInternos() throws Exception {
        String rota = "/api/teste/falha-forcada";
        RequestMappingInfo mapeamento = RequestMappingInfo.paths(rota)
                .options(rotas.getBuilderConfiguration()).build();
        rotas.registerMapping(mapeamento, new RotaQueFalha(), RotaQueFalha.class.getDeclaredMethod("falhar"));
        try {
            MockHttpServletResponse resposta =
                    problema(mvc.perform(requisicao(GET, rota, token)), 500, "Erro interno")
                            .andExpect(jsonPath("$.detail")
                                    .value("Ocorreu um erro inesperado. Tente novamente mais tarde."))
                            .andReturn().getResponse();
            assertThat(corpo(resposta)).doesNotContain("SEGREDO-INTERNO", "Exception", "usuarios", "trace", "at com.");
        } finally {
            rotas.unregisterMapping(mapeamento);
        }
    }

    @Test
    void deveUsarOMesmoFormatoNosErrosForaDoSpringMvc() throws Exception {
        ResultActions resposta = mvc.perform(requisicao(GET, "/error", null).with(requisicao -> {
            requisicao.setDispatcherType(DispatcherType.ERROR);
            requisicao.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 400);
            return requisicao;
        }));

        problema(resposta, 400, "Requisição inválida")
                .andExpect(jsonPath("$.detail").value("A requisição não pôde ser processada."));
    }

    private ResultActions enviar(String corpo) throws Exception {
        return mvc.perform(requisicao(POST, CONTAS, token).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private static ResultActions problema(ResultActions resposta, int status, String titulo) throws Exception {
        return resposta.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.title").value(titulo));
    }

    static class RotaQueFalha {

        public void falhar() {
            throw new IllegalStateException("SEGREDO-INTERNO: falha ao ler a tabela usuarios");
        }
    }
}
