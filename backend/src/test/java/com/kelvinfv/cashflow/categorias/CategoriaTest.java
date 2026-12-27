package com.kelvinfv.cashflow.categorias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

class CategoriaTest extends TesteComTransacoes {

    @Test
    void deveCriarEDevolverLocation() throws Exception {
        MockHttpServletResponse resposta = criar("  Viagem ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Viagem"))
                .andReturn().getResponse();

        long id = idDe(resposta);
        assertThat(resposta.getHeader("Location")).isEqualTo(CATEGORIAS + "/" + id);
        mvc.perform(requisicao(GET, resposta.getHeader("Location"), tokenAna))
                .andExpect(status().isOk())
                .andExpect(content().json(corpo(resposta)));
        assertThat(linha("categorias", id)).containsEntry("usuario_id", ana.getId()).containsEntry("nome", "Viagem");
    }

    @Test
    void deveListarSoAsPropriasEmOrdemDeNome() throws Exception {
        novaCategoria(ana, "Viagem");
        novaCategoria(bia, "Categoria da Bia");
        novaCategoria(ana, "Presentes");

        mvc.perform(requisicao(GET, CATEGORIAS, tokenAna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nome", contains("Presentes", "Viagem")));
    }

    @Test
    void deveRenomear() throws Exception {
        long id = novaCategoria(ana, "Viagem");

        alterar(id, "Férias")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Férias"));

        assertThat(linha("categorias", id)).containsEntry("nome", "Férias").containsEntry("usuario_id", ana.getId());
    }

    @Test
    void deveAceitarMudarSoAsMaiusculasDoProprioNome() throws Exception {
        long id = novaCategoria(ana, "Viagem");

        alterar(id, "Viagem").andExpect(status().isOk());
        alterar(id, "VIAGEM").andExpect(status().isOk());

        assertThat(linha("categorias", id)).containsEntry("nome", "VIAGEM");
    }

    @Test
    void deveExcluirEDevolver404NaSegundaVez() throws Exception {
        long id = novaCategoria(ana, "Viagem");
        novaCategoria(ana, "Outra");

        mvc.perform(requisicao(DELETE, CATEGORIAS + "/" + id, tokenAna))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mvc.perform(requisicao(DELETE, CATEGORIAS + "/" + id, tokenAna)).andExpect(status().isNotFound());
        mvc.perform(requisicao(GET, CATEGORIAS + "/" + id, tokenAna)).andExpect(status().isNotFound());

        assertThat(contar("categorias")).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Educação", "educação", "EDUCAÇÃO", " eDuCaÇãO ", "\u00A0Educação", "Educação\u202F",
            "\u200BEducação\uFEFF"})
    void deveDevolver409SemDiferenciarMaiusculas(String repetido) throws Exception {
        novaCategoria(ana, "Educação");
        long outra = novaCategoria(ana, "Viagem");

        conflito(criar(repetido));
        conflito(alterar(outra, repetido));

        assertThat(linha("categorias", outra)).containsEntry("nome", "Viagem");
        assertThat(contar("categorias")).isEqualTo(2);
    }

    @Test
    void deveAceitarMesmoNomeParaUsuariosDiferentes() throws Exception {
        novaCategoria(bia, "Viagem");

        criar("Viagem").andExpect(status().isCreated());
    }

    @Test
    void deveDevolver409QuandoPerdeACorridaNoIndiceUnico() throws Exception {
        long outra = novaCategoria(ana, "Outra");

        MockHttpServletResponse criacao = disputar(() -> novaCategoria(ana, "Viagem"),
                () -> criar("VIAGEM").andReturn().getResponse());
        MockHttpServletResponse alteracao = disputar(() -> novaCategoria(ana, "Presentes"),
                () -> alterar(outra, "PRESENTES").andReturn().getResponse());

        for (MockHttpServletResponse resposta : List.of(criacao, alteracao)) {
            assertThat(resposta.getStatus()).isEqualTo(409);
            assertThat(corpo(resposta)).contains("Você já tem uma categoria com este nome.");
        }
        assertThat(jdbc.queryForList("select nome from categorias order by nome", String.class))
                .containsExactly("Outra", "Presentes", "Viagem");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Sem categoria", "SEM CATEGORIA", " sem   categoria ", "Sem\u00A0categoria", "Sém Catégoria"})
    void deveRecusarONomeReservado(String nome) throws Exception {
        long id = novaCategoria(ana, "Viagem");

        for (ResultActions resposta : List.of(criar(nome), alterar(id, nome))) {
            resposta.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.erros[*].campo", contains("nome")))
                    .andExpect(jsonPath("$.erros[0].mensagem")
                            .value("\"Sem categoria\" é reservado para as transações que não têm categoria."));
        }
        assertThat(contar("categorias")).isEqualTo(1);
        assertThat(linha("categorias", id)).containsEntry("nome", "Viagem");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\u00A0", "\u0301", "\u200B", " \u200B\u00A0\uFEFF ", "\u0301\u200B\u0301", "Via\u0000gem"})
    void deveRecusarNomeVazioOuComCaractereInvalido(String nome) throws Exception {
        criar(nome).andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros[*].campo", contains("nome")));
        assertThat(contar("categorias")).isZero();
    }

    @Test
    void deveLimitarNomeA60Caracteres() throws Exception {
        criar("a".repeat(61)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros", hasSize(1)));
        criar("a".repeat(60)).andExpect(status().isCreated());
    }

    @Test
    void deveDesvincularTransacoesEApagarRegrasAoExcluirCategoriaEmUso() throws Exception {
        long conta = novaConta(ana, "Banco");
        long excluida = novaCategoria(ana, "Viagem");
        long mantida = novaCategoria(ana, "Mercado");
        long regraDaExcluida = novaRegra(ana, "hotel", excluida, 1);
        long regraDaMantida = novaRegra(ana, "feira", mantida, 2);
        long manual = novaTransacao(ana, conta, "Hotel", excluida, true);
        long automatica = novaTransacao(ana, conta, "Hotel", excluida, false);
        long deOutraCategoria = novaTransacao(ana, conta, "Feira", mantida, true);
        long semCategoriaManual = novaTransacao(ana, conta, "Hotel", null, true);

        mvc.perform(requisicao(DELETE, CATEGORIAS + "/" + excluida, tokenAna)).andExpect(status().isNoContent());

        for (long id : new long[] {manual, automatica}) {
            assertThat(linha("transacoes", id)).containsEntry("categoria_id", null)
                    .containsEntry("categoria_manual", false).containsEntry("usuario_id", ana.getId())
                    .containsEntry("valor_centavos", -1000L);
        }
        assertThat(linha("transacoes", deOutraCategoria)).containsEntry("categoria_id", mantida)
                .containsEntry("categoria_manual", true);
        assertThat(linha("transacoes", semCategoriaManual)).containsEntry("categoria_manual", true);
        assertThat(jdbc.queryForList("select id from regras", Long.class))
                .containsExactly(regraDaMantida).doesNotContain(regraDaExcluida);
    }

    private ResultActions criar(String nome) throws Exception {
        return mvc.perform(requisicao(POST, CATEGORIAS, tokenAna, campos("nome", nome)));
    }

    private ResultActions alterar(long id, String nome) throws Exception {
        return mvc.perform(requisicao(PUT, CATEGORIAS + "/" + id, tokenAna, campos("nome", nome)));
    }

    private static void conflito(ResultActions resposta) throws Exception {
        resposta.andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Você já tem uma categoria com este nome."));
    }
}
