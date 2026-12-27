package com.kelvinfv.cashflow.transacoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.math.BigDecimal;
import java.math.BigInteger;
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

class TransacaoTest extends TesteComTransacoes {

    private static final long LIMITE = 1_000_000_000_000L;

    private long conta;
    private long mercado;
    private long transporte;

    @BeforeEach
    void criarContaECategorias() {
        conta = novaConta(ana, "Banco");
        mercado = novaCategoria(ana, "Mercado");
        transporte = novaCategoria(ana, "Transporte");
    }

    @Test
    void deveCriarComCategoriaEscolhidaEDevolverLocation() throws Exception {
        novaRegra(ana, "feira", transporte, 0);
        Map<String, Object> pedido = pedido();
        pedido.put("descricao", "  Feira de Domingo ");
        pedido.put("categoriaId", mercado);

        MockHttpServletResponse resposta = criar(pedido)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data").value("2031-03-10"))
                .andExpect(jsonPath("$.descricao").value("Feira de Domingo"))
                .andExpect(jsonPath("$.valorCentavos").value(-1234))
                .andExpect(jsonPath("$.conta.id").value(conta))
                .andExpect(jsonPath("$.conta.nome").value("Banco"))
                .andExpect(jsonPath("$.categoria.id").value(mercado))
                .andExpect(jsonPath("$.categoria.nome").value("Mercado"))
                .andExpect(jsonPath("$.categoriaManual").value(true))
                .andReturn().getResponse();

        long id = idDe(resposta);
        assertThat(resposta.getHeader("Location")).isEqualTo(TRANSACOES + "/" + id);
        mvc.perform(requisicao(GET, resposta.getHeader("Location"), tokenAna))
                .andExpect(status().isOk())
                .andExpect(content().json(corpo(resposta)));
        assertThat(linha("transacoes", id)).containsEntry("usuario_id", ana.getId())
                .containsEntry("descricao_original", "Feira de Domingo")
                .containsEntry("descricao_normalizada", "FEIRA DE DOMINGO")
                .containsEntry("descricao_original_normalizada", "FEIRA DE DOMINGO");
    }

    @Test
    void deveCategorizarPelaRegraDeMaiorPrecedenciaQuandoNaoVemCategoria() throws Exception {
        novaRegra(ana, "feira", transporte, 2);
        novaRegra(ana, "FÉIRA", mercado, 1);

        criar(pedido()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoria.nome").value("Mercado"))
                .andExpect(jsonPath("$.categoriaManual").value(false));
    }

    @Test
    void deveFicarSemCategoriaQuandoNenhumaRegraDoUsuarioCasa() throws Exception {
        novaRegra(ana, "ônibus", transporte, 1);
        novaRegra(bia, "feira", novaCategoria(bia, "Mercado"), 1);

        criar(pedido()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoria").value(nullValue()))
                .andExpect(jsonPath("$.categoriaManual").value(false));
    }

    @ParameterizedTest
    @ValueSource(longs = {-LIMITE, -1, 1, LIMITE})
    void deveAceitarValorAteOLimite(long valor) throws Exception {
        criar(com("valorCentavos", valor)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorCentavos").value(valor));
    }

    static Stream<Arguments> camposInvalidos() {
        return Stream.of(
                Arguments.of("valorCentavos", 0, "O valor não pode ser zero."),
                Arguments.of("valorCentavos", LIMITE + 1, "O valor não pode passar de R$ 10 bilhões."),
                Arguments.of("valorCentavos", -LIMITE - 1, "O valor não pode passar de R$ 10 bilhões."),
                Arguments.of("valorCentavos", null, "Informe o valor em centavos."),
                Arguments.of("valorCentavos", new BigDecimal("10.5"), "Valor inválido."),
                Arguments.of("valorCentavos", new BigDecimal("0.5"), "Valor inválido."),
                Arguments.of("valorCentavos", "dez", "Valor inválido."),
                Arguments.of("data", null, "Informe a data."),
                Arguments.of("data", "10/03/2031", "Valor inválido."),
                Arguments.of("data", "2031-02-30", "Valor inválido."),
                Arguments.of("data", "2026-02-30", "Valor inválido."),
                Arguments.of("data", 22_349, "Valor inválido."),
                Arguments.of("data", List.of(2031, 3, 10), "Valor inválido."),
                Arguments.of("data", campos("ano", 2031), "Valor inválido."),
                Arguments.of("data", true, "Valor inválido."),
                Arguments.of("data", "", "Valor inválido."),
                Arguments.of("data", " 2031-03-10 ", "Valor inválido."),
                Arguments.of("data", "2031-3-10", "Valor inválido."),
                Arguments.of("data", "2031-03-10T00:00:00", "Valor inválido."),
                Arguments.of("data", "2031-03-10T00:00:00Z", "Valor inválido."),
                Arguments.of("valorCentavos", new BigInteger("9223372036854775808"), "Valor inválido."),
                Arguments.of("valorCentavos", new BigInteger("9".repeat(1000)), "Valor inválido."),
                Arguments.of("contaId", new BigInteger("-9223372036854775809"), "Valor inválido."),
                Arguments.of("categoriaId", new BigInteger("99999999999999999999"), "Valor inválido."),
                Arguments.of("data", "1899-12-31", "A data precisa ficar entre 1900 e 2999."),
                Arguments.of("data", "3000-01-01", "A data precisa ficar entre 1900 e 2999."),
                Arguments.of("descricao", null, "Informe a descrição."),
                Arguments.of("descricao", "  ", "Informe a descrição."),
                Arguments.of("descricao", "\u0301", "Informe a descrição."),
                Arguments.of("descricao", "\u200B", "Informe a descrição."),
                Arguments.of("descricao", "a\u0000b", "A descrição contém caracteres inválidos."),
                Arguments.of("descricao", "a".repeat(256), "A descrição pode ter no máximo 255 caracteres."),
                Arguments.of("contaId", null, "Informe a conta."));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @MethodSource("camposInvalidos")
    void deveRecusarCampoInvalido(String campo, Object valor, String mensagem) throws Exception {
        criar(com(campo, valor)).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.erros[*].campo", contains(campo)))
                .andExpect(jsonPath("$.erros[0].mensagem").value(mensagem));
        assertThat(contar("transacoes")).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1900-01-01", "2999-12-31"})
    void deveAceitarDatasNosLimites(String data) throws Exception {
        criar(com("data", data)).andExpect(status().isCreated()).andExpect(jsonPath("$.data").value(data));
    }

    /** "ß" vira "SS": a forma normalizada passa dos 255 caracteres da descrição. */
    @Test
    void deveAceitarDescricaoDe255CaracteresQueCresceAoNormalizar() throws Exception {
        criar(com("descricao", "ß".repeat(255))).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Fam\u00EDlia \uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", "\u2764\uFE0F"})
    void deveGuardarEmojiCompostoComoVeio(String descricao) throws Exception {
        criar(com("descricao", "\u00A0" + descricao + "\u200B")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.descricao").value(descricao));
    }

    @Test
    void deveManterACategoriaAutomaticaQuandoAEdicaoNaoATroca() throws Exception {
        long automatica = novaTransacao(ana, conta, "Feira", mercado, false);
        long semCategoria = novaTransacao(ana, conta, "Pix", null, false);

        editar(automatica, "Feira do Zé", mercado).andExpect(status().isOk())
                .andExpect(jsonPath("$.descricao").value("Feira do Zé"))
                .andExpect(jsonPath("$.categoria.id").value(mercado))
                .andExpect(jsonPath("$.categoriaManual").value(false));
        editar(semCategoria, "Pix do Zé", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria").value(nullValue()))
                .andExpect(jsonPath("$.categoriaManual").value(false));
    }

    @Test
    void deveMarcarComoManualQuandoACategoriaMuda() throws Exception {
        long id = novaTransacao(ana, conta, "Feira", mercado, false);

        editar(id, "Feira", transporte).andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria.nome").value("Transporte"))
                .andExpect(jsonPath("$.categoriaManual").value(true));
        // Repetir a mesma categoria depois não desfaz a escolha.
        editar(id, "Feira", transporte).andExpect(jsonPath("$.categoriaManual").value(true));

        assertThat(linha("transacoes", id)).containsEntry("categoria_id", transporte)
                .containsEntry("categoria_manual", true);
    }

    @Test
    void deveMarcarComoManualQuandoOUsuarioTiraACategoria() throws Exception {
        long comNulo = novaTransacao(ana, conta, "Feira", mercado, false);
        long comCampoAusente = novaTransacao(ana, conta, "Feira", mercado, false);

        editar(comNulo, "Feira", null).andExpect(status().isOk());
        mvc.perform(requisicao(PUT, TRANSACOES + "/" + comCampoAusente, tokenAna, campos("descricao", "Feira")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria").value(nullValue()));

        for (long id : new long[] {comNulo, comCampoAusente}) {
            assertThat(linha("transacoes", id)).containsEntry("categoria_id", null)
                    .containsEntry("categoria_manual", true);
        }
    }

    @Test
    void deveMudarSoADescricaoAtualEACategoriaNaEdicao() throws Exception {
        long outraConta = novaConta(ana, "Carteira");
        long id = novaTransacao(ana, conta, "Feira", null, false);
        Map<String, Object> esperada = linha("transacoes", id);
        esperada.put("descricao", "Ônibus");
        esperada.put("descricao_normalizada", "ONIBUS");
        esperada.put("categoria_id", transporte);
        esperada.put("categoria_manual", true);

        mvc.perform(requisicao(PUT, TRANSACOES + "/" + id, tokenAna, campos("descricao", " Ônibus ",
                "categoriaId", transporte, "valorCentavos", 999, "data", "2030-01-01", "contaId", outraConta,
                "descricaoOriginal", "Invadida", "usuarioId", bia.getId(), "id", 1)))
                .andExpect(status().isOk());

        assertThat(linha("transacoes", id)).isEqualTo(esperada);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\u0301", "a\u0000b"})
    void deveRecusarDescricaoInvalidaNaEdicao(String descricao) throws Exception {
        long id = novaTransacao(ana, conta, "Feira", mercado, false);

        editar(id, descricao, transporte).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", contains("descricao")));

        assertThat(linha("transacoes", id)).containsEntry("descricao", "Feira").containsEntry("categoria_id", mercado);
    }

    @Test
    void deveLimitarADescricaoA255CaracteresNaEdicao() throws Exception {
        long id = novaTransacao(ana, conta, "Feira", mercado, false);

        editar(id, "a".repeat(256), mercado).andExpect(status().isBadRequest());
        editar(id, "a".repeat(255), mercado).andExpect(status().isOk());
    }

    @Test
    void deveExcluirSoATransacaoPedidaEDevolver404NaSegundaVez() throws Exception {
        novaTransacao(ana, conta, "Feira", mercado, false);
        novaTransacao(bia, novaConta(bia, "Banco"), "Feira", null, false);
        List<String> semAExcluida = fotografiaDoBanco();
        long id = novaTransacao(ana, conta, "Feira", mercado, true);

        excluir(id).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertThat(fotografiaDoBanco()).isEqualTo(semAExcluida);

        excluir(id).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Transação não encontrada."));
        mvc.perform(requisicao(GET, TRANSACOES + "/" + id, tokenAna)).andExpect(status().isNotFound());
        assertThat(fotografiaDoBanco()).isEqualTo(semAExcluida);
    }

    @Test
    void deveDevolver204E404QuandoExclusoesSaoSimultaneas() throws Exception {
        long id = novaTransacao(ana, conta, "Feira", mercado, false);

        assertThat(statusEmParalelo(2,
                () -> executar(requisicao(DELETE, TRANSACOES + "/" + id, tokenAna)).getStatus()))
                .containsExactly(204, 404);
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void devePermitirExcluirContaQueFicouSemTransacoes() throws Exception {
        long id = novaTransacao(ana, conta, "Feira", mercado, false);
        mvc.perform(requisicao(DELETE, CONTAS + "/" + conta, tokenAna)).andExpect(status().isConflict());

        excluir(id).andExpect(status().isNoContent());

        mvc.perform(requisicao(DELETE, CONTAS + "/" + conta, tokenAna)).andExpect(status().isNoContent());
        assertThat(contar("contas")).isZero();
    }

    @Test
    void deveListarTodosOsCamposQueFaltam() throws Exception {
        criar(campos()).andExpect(status().isBadRequest()).andExpect(jsonPath("$.erros[*].campo",
                containsInAnyOrder("contaId", "data", "descricao", "valorCentavos")));
    }

    @Test
    void naoDeveExcluirContaComTransacoes() throws Exception {
        novaTransacao(ana, conta, "Feira", mercado, false);
        List<String> antes = fotografiaDoBanco();

        mvc.perform(requisicao(DELETE, CONTAS + "/" + conta, tokenAna))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Esta conta tem transações e não pode ser excluída."));

        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    private Map<String, Object> pedido() {
        return campos("contaId", conta, "data", "2031-03-10", "descricao", "Feira", "valorCentavos", -1234);
    }

    private Map<String, Object> com(String campo, Object valor) {
        Map<String, Object> pedido = pedido();
        pedido.put(campo, valor);
        return pedido;
    }

    private ResultActions criar(Map<String, Object> pedido) throws Exception {
        return mvc.perform(requisicao(POST, TRANSACOES, tokenAna, pedido));
    }

    private ResultActions excluir(long id) throws Exception {
        return mvc.perform(requisicao(DELETE, TRANSACOES + "/" + id, tokenAna));
    }

    private ResultActions editar(long id, String descricao, Long categoria) throws Exception {
        return mvc.perform(requisicao(PUT, TRANSACOES + "/" + id, tokenAna,
                campos("descricao", descricao, "categoriaId", categoria)));
    }
}
