package com.kelvinfv.cashflow.categorias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

class RegraTest extends TesteComTransacoes {

    private long mercado;
    private long transporte;

    @BeforeEach
    void criarCategorias() {
        mercado = novaCategoria(ana, "Mercado");
        transporte = novaCategoria(ana, "Transporte");
    }

    @Test
    void deveCriarEDevolverLocation() throws Exception {
        MockHttpServletResponse resposta = criar("  Pão de Açúcar ", mercado, 10)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.texto").value("Pão de Açúcar"))
                .andExpect(jsonPath("$.prioridade").value(10))
                .andExpect(jsonPath("$.categoria.id").value(mercado))
                .andExpect(jsonPath("$.categoria.nome").value("Mercado"))
                .andReturn().getResponse();

        long id = idDe(resposta);
        assertThat(resposta.getHeader("Location")).isEqualTo(REGRAS + "/" + id);
        mvc.perform(requisicao(GET, resposta.getHeader("Location"), tokenAna))
                .andExpect(status().isOk())
                .andExpect(content().json(corpo(resposta)));
        assertThat(linha("regras", id)).containsEntry("usuario_id", ana.getId())
                .containsEntry("texto_normalizado", "PAO DE ACUCAR");
    }

    @Test
    void deveListarSoAsPropriasPorPrioridadeEDepoisPorId() throws Exception {
        novaRegra(ana, "terceira", mercado, 5);
        novaRegra(ana, "quarta", transporte, 5);
        novaRegra(ana, "segunda", mercado, 1);
        novaRegra(ana, "primeira", mercado, 0);
        novaRegra(bia, "da bia", novaCategoria(bia, "Mercado"), 0);

        mvc.perform(requisicao(GET, REGRAS, tokenAna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].texto", contains("primeira", "segunda", "terceira", "quarta")));
    }

    @Test
    void deveAlterarTodosOsCampos() throws Exception {
        long id = novaRegra(ana, "feira", mercado, 1);

        alterar(id, "Táxi", transporte, 7)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.texto").value("Táxi"))
                .andExpect(jsonPath("$.prioridade").value(7))
                .andExpect(jsonPath("$.categoria.nome").value("Transporte"));

        assertThat(linha("regras", id)).containsEntry("texto", "Táxi").containsEntry("texto_normalizado", "TAXI")
                .containsEntry("categoria_id", transporte).containsEntry("prioridade", 7);
    }

    @Test
    void deveExcluirSemMexerNasTransacoesJaCategorizadas() throws Exception {
        long id = novaRegra(ana, "feira", mercado, 1);
        long transacao = novaTransacao(ana, novaConta(ana, "Banco"), "Feira", mercado, false);

        mvc.perform(requisicao(DELETE, REGRAS + "/" + id, tokenAna)).andExpect(status().isNoContent());
        mvc.perform(requisicao(DELETE, REGRAS + "/" + id, tokenAna)).andExpect(status().isNotFound());
        mvc.perform(requisicao(GET, REGRAS + "/" + id, tokenAna)).andExpect(status().isNotFound());

        assertThat(contar("regras")).isZero();
        assertThat(linha("transacoes", transacao)).containsEntry("categoria_id", mercado);
    }

    static Stream<Arguments> pedidosInvalidos() {
        return Stream.of(
                Arguments.of("texto ausente", campos("prioridade", 1), "texto"),
                Arguments.of("texto vazio", campos("texto", "", "prioridade", 1), "texto"),
                Arguments.of("texto só com espaços", campos("texto", " \u00A0 ", "prioridade", 1), "texto"),
                Arguments.of("texto só com um acento solto", campos("texto", "\u0301", "prioridade", 1), "texto"),
                Arguments.of("texto invisível", campos("texto", "\u200B", "prioridade", 1), "texto"),
                Arguments.of("texto com NUL", campos("texto", "a\u0000b", "prioridade", 1), "texto"),
                Arguments.of("texto longo", campos("texto", "a".repeat(201), "prioridade", 1), "texto"),
                Arguments.of("prioridade ausente", campos("texto", "a"), "prioridade"),
                Arguments.of("prioridade negativa", campos("texto", "a", "prioridade", -1), "prioridade"),
                Arguments.of("prioridade alta", campos("texto", "a", "prioridade", 10_000), "prioridade"),
                Arguments.of("prioridade decimal", campos("texto", "a", "prioridade", 1.5), "prioridade"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pedidosInvalidos")
    void deveRecusarPedidoInvalido(String caso, Map<String, Object> pedido, String campo) throws Exception {
        long id = novaRegra(ana, "feira", mercado, 1);
        List<String> antes = fotografiaDoBanco();
        pedido.put("categoriaId", mercado);

        for (ResultActions resposta : List.of(mvc.perform(requisicao(POST, REGRAS, tokenAna, pedido)),
                mvc.perform(requisicao(PUT, REGRAS + "/" + id, tokenAna, pedido)))) {
            resposta.andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros[*].campo", contains(campo)));
        }
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    @Test
    void deveExigirACategoria() throws Exception {
        mvc.perform(requisicao(POST, REGRAS, tokenAna, campos("texto", "feira", "prioridade", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", contains("categoriaId")));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 9999})
    void deveAceitarOsLimites(int prioridade) throws Exception {
        criar("a".repeat(200), mercado, prioridade).andExpect(status().isCreated());
    }

    @Test
    void deveLimitarA200RegrasPorUsuario() throws Exception {
        for (int i = 0; i < 199; i++) {
            novaRegra(ana, "regra " + i, mercado, 1);
        }
        long ultima = idDe(criar("a 200a", mercado, 1).andExpect(status().isCreated()).andReturn().getResponse());

        criar("a 201a", mercado, 1).andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Conflito"))
                .andExpect(jsonPath("$.detail")
                        .value("Você já tem 200 regras, o máximo permitido. Exclua uma para criar outra."));
        assertThat(contar("regras")).isEqualTo(200);

        // O teto é por usuário, não impede alterar e volta a permitir depois de uma exclusão.
        mvc.perform(requisicao(POST, REGRAS, tokenBia,
                campos("texto", "feira", "categoriaId", novaCategoria(bia, "Mercado"), "prioridade", 1)))
                .andExpect(status().isCreated());
        alterar(ultima, "alterada", mercado, 1).andExpect(status().isOk());
        mvc.perform(requisicao(DELETE, REGRAS + "/" + ultima, tokenAna)).andExpect(status().isNoContent());
        criar("outra", mercado, 1).andExpect(status().isCreated());
    }

    /** Milhares de acentos soltos: só o tamanho é recusado, sem normalizar o texto inteiro antes. */
    @Test
    void deveRecusarTextoEnormeSoPeloTamanho() throws Exception {
        criar("\u0301".repeat(30_000), mercado, 1).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].mensagem", contains("O texto pode ter no máximo 200 caracteres.")));
    }

    private ResultActions criar(String texto, long categoria, int prioridade) throws Exception {
        return mvc.perform(requisicao(POST, REGRAS, tokenAna,
                campos("texto", texto, "categoriaId", categoria, "prioridade", prioridade)));
    }

    private ResultActions alterar(long id, String texto, long categoria, int prioridade) throws Exception {
        return mvc.perform(requisicao(PUT, REGRAS + "/" + id, tokenAna,
                campos("texto", texto, "categoriaId", categoria, "prioridade", prioridade)));
    }
}
