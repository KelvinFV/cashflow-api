package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;

class PerfilTest extends TesteComTransacoes {

    private static final Layout COM_VALOR = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1,
            2, null, null, false);
    private static final List<String> CABECALHO = List.of("data", "descricao", "valor");

    @Autowired
    private PerfilService perfis;

    @Test
    void deveCriarLerAlterarEApagar() throws Exception {
        Map<String, Object> comValor = layout("inverterSinal", true);
        MockHttpServletResponse criado = pedir(POST, PERFIS, perfil("  Banco Aurora ", comValor));
        long id = idDe(criado);
        assertThat(criado.getStatus()).isEqualTo(201);
        assertThat(criado.getHeader("Location")).isEqualTo(PERFIS + "/" + id);
        conferir(criado, id, "Banco Aurora", comValor);
        conferir(pedir(GET, PERFIS + "/" + id, null), id, "Banco Aurora", comValor);

        // Troca todos os campos: da coluna única para o par.
        Map<String, Object> comPar = layout("separador", "VIRGULA", "decimal", "PONTO", "temCabecalho", false,
                "colunaData", 49, "colunaDescricao", 3, "colunaValor", null, "colunaDebito", 0, "colunaCredito", 1,
                "inverterSinal", false);
        MockHttpServletResponse alterado = pedir(PUT, PERFIS + "/" + id, perfil("Horizonte", comPar));
        assertThat(alterado.getStatus()).isEqualTo(200);
        conferir(alterado, id, "Horizonte", comPar);
        conferir(pedir(GET, PERFIS + "/" + id, null), id, "Horizonte", comPar);

        MockHttpServletResponse apagado = pedir(DELETE, PERFIS + "/" + id, null);
        assertThat(apagado.getStatus()).isEqualTo(204);
        assertThat(corpo(apagado)).isEmpty();
        assertThat(pedir(GET, PERFIS + "/" + id, null).getStatus()).isEqualTo(404);
        assertThat(pedir(DELETE, PERFIS + "/" + id, null).getStatus()).isEqualTo(404);
        assertThat(contar("perfis_de_importacao")).isZero();
    }

    @Test
    void deveListarPorNome() throws Exception {
        mvc.perform(requisicao(GET, PERFIS, tokenAna)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        for (String nome : List.of("Horizonte", "Aurora", "Nublado")) {
            novoPerfil(ana, nome);
        }

        mvc.perform(requisicao(GET, PERFIS, tokenAna)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nome", contains("Aurora", "Horizonte", "Nublado")))
                .andExpect(jsonPath("$[0].layout.colunaValor").value(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Banco Ágora", "banco ágora", "BANCO ÁGORA", " Banco Ágora\u00A0"})
    void deveDevolver409ParaNomeRepetidoSemDiferenciarMaiusculas(String nome) throws Exception {
        novoPerfil(ana, "Banco Ágora");
        long outro = novoPerfil(ana, "Outro");

        conflito(pedir(POST, PERFIS, perfil(nome, layout())));
        conflito(pedir(PUT, PERFIS + "/" + outro, perfil(nome, layout())));
        assertThat(nomes()).containsExactly("Banco Ágora", "Outro");
    }

    @Test
    void deveAceitarOMesmoNomeEmOutroUsuarioEAoAlterarOProprioPerfil() throws Exception {
        long id = novoPerfil(ana, "Aurora");

        assertThat(executar(requisicao(POST, PERFIS, tokenBia, perfil("Aurora", layout()))).getStatus())
                .isEqualTo(201);
        assertThat(pedir(PUT, PERFIS + "/" + id, perfil("AURORA", layout())).getStatus()).isEqualTo(200);
        assertThat(linha("perfis_de_importacao", id)).containsEntry("nome", "AURORA");
    }

    @Test
    void deveDevolver409NasCorridasPeloMesmoNome() throws Exception {
        conflito(disputar(() -> perfis.criar(new PerfilRequest("Aurora", COM_VALOR, CABECALHO), ana.getId()),
                () -> pedir(POST, PERFIS, perfil("AURORA", layout()))));

        long outro = novoPerfil(ana, "Outro");
        conflito(disputar(() -> perfis.criar(new PerfilRequest("Horizonte", COM_VALOR, CABECALHO), ana.getId()),
                () -> pedir(PUT, PERFIS + "/" + outro, perfil("horizonte", layout()))));

        assertThat(nomes()).containsExactly("Aurora", "Horizonte", "Outro");
    }

    @Test
    void deveResolverAsCorridasComAExclusao() throws Exception {
        long primeiro = novoPerfil(ana, "Aurora");
        MockHttpServletResponse exclusao = disputar(() -> perfis.excluir(primeiro, ana.getId()),
                () -> pedir(DELETE, PERFIS + "/" + primeiro, null));
        assertThat(exclusao.getStatus()).isEqualTo(404);

        long segundo = novoPerfil(ana, "Aurora");
        MockHttpServletResponse alteracao = disputar(() -> perfis.excluir(segundo, ana.getId()),
                () -> pedir(PUT, PERFIS + "/" + segundo, perfil("Outro", layout())));
        assertThat(alteracao.getStatus()).isEqualTo(409);
        assertThat(contar("perfis_de_importacao")).isZero();
    }

    @Test
    void deveDevolver401QuandoOUsuarioDoTokenNaoExisteMais() throws Exception {
        jdbc.update("delete from usuarios where id = ?", ana.getId());

        mvc.perform(requisicao(POST, PERFIS, tokenAna, perfil("Aurora", layout())))
                .andExpect(status().isUnauthorized()).andExpect(header().string("WWW-Authenticate", "Bearer"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  ", "\u200B", "Aur\u0007ora",
        "1234567890123456789012345678901234567890123456789012345678901"})
    void deveRecusarNomeInvalido(String nome) throws Exception {
        recusou(pedir(POST, PERFIS, perfil(nome, layout())), "nome");
        assertThat(contar("perfis_de_importacao")).isZero();
    }

    /** O campo que o erro deve apontar e as trocas em relação ao layout válido. */
    static Stream<Arguments> layoutsIncoerentes() {
        return Stream.of(
                caso("separador", "separador", null),
                caso("separador", "separador", "TAB"),
                caso("separador", "separador", 0),
                caso("decimal", "decimal", null),
                caso("decimal", "decimal", "VÍRGULA"),
                caso("temCabecalho", "temCabecalho", null),
                caso("inverterSinal", "inverterSinal", null),
                caso("colunaData", "colunaData", null),
                caso("colunaData", "colunaData", -1),
                caso("colunaData", "colunaData", 50),
                caso("colunaData", "colunaData", 1.5),
                caso("colunaDescricao", "colunaDescricao", null),
                caso("colunaDescricao", "colunaDescricao", 50),
                caso("colunaDescricao", "colunaDescricao", 0),
                caso("colunaValor", "colunaValor", -1),
                caso("colunaValor", "colunaValor", 50),
                caso("colunaValor", "colunaValor", 0),
                caso("colunaValor", "colunaValor", 1),
                caso("colunaValor", "colunaValor", null),
                caso("colunaValor", "colunaDebito", 3),
                caso("colunaValor", "colunaCredito", 3),
                caso("colunaValor", "colunaDebito", 3, "colunaCredito", 4),
                caso("colunaCredito", "colunaValor", null, "colunaDebito", 2),
                caso("colunaDebito", "colunaValor", null, "colunaCredito", 2),
                caso("colunaDebito", "colunaValor", null, "colunaDebito", 50, "colunaCredito", 3),
                caso("colunaCredito", "colunaValor", null, "colunaDebito", 2, "colunaCredito", 50),
                caso("colunaDebito", "colunaValor", null, "colunaDebito", 0, "colunaCredito", 3),
                caso("colunaCredito", "colunaValor", null, "colunaDebito", 2, "colunaCredito", 1),
                caso("colunaCredito", "colunaValor", null, "colunaDebito", 2, "colunaCredito", 2),
                caso("inverterSinal", "colunaValor", null, "colunaDebito", 2, "colunaCredito", 3,
                        "inverterSinal", true));
    }

    private static Arguments caso(String campo, Object... trocas) {
        return Arguments.of(campo, layout(trocas));
    }

    /** O mesmo layout tem de ser recusado, com o mesmo campo, ao salvar o perfil e ao usar o arquivo. */
    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("layoutsIncoerentes")
    void deveApontarOCampoDoLayoutEmTodasAsRotas(String campo, Map<String, Object> layout) throws Exception {
        long id = novoPerfil(ana, "Aurora");
        // Tem 50 colunas, para nenhuma coluna de 0 a 49 faltar no arquivo.
        byte[] arquivo = extrato("01/12/2026;Feira;1,00" + ";".repeat(47) + "x");
        Map<String, Object> pedido = campos("contaId", novaConta(ana, "Banco"), "layout", layout);
        List<String> antes = fotografiaDoBanco();

        recusou(pedir(POST, PERFIS, perfil("Novo", layout)), "layout." + campo);
        recusou(pedir(PUT, PERFIS + "/" + id, perfil("Aurora", layout)), "layout." + campo);
        recusou(enviarArquivo(IMPORTACOES + "/previa", arquivo, pedido, tokenAna), "layout." + campo);
        recusou(enviarArquivo(IMPORTACOES, arquivo, pedido, tokenAna), "layout." + campo);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    @ParameterizedTest
    @CsvSource({"colunaData, 3", "colunaDescricao, 3", "colunaValor, 3", "colunaValor, 49"})
    void deveApontarAColunaQueOArquivoNaoTem(String campo, int coluna) throws Exception {
        Map<String, Object> pedido = campos("contaId", novaConta(ana, "Banco"), "layout", layout(campo, coluna));

        for (String rota : List.of(IMPORTACOES + "/previa", IMPORTACOES)) {
            MockHttpServletResponse resposta =
                    enviarArquivo(rota, extrato("01/12/2026;Feira;1,00"), pedido, tokenAna);
            recusou(resposta, "layout." + campo);
            assertThat(corpo(resposta)).contains("O arquivo não tem esta coluna.");
        }
    }

    @Test
    void deveApontarOQueFaltaNoPedido() throws Exception {
        byte[] arquivo = extrato("01/12/2026;Feira;1,00");

        recusou(pedir(POST, PERFIS, campos("nome", "Aurora")), "layout");
        for (String rota : List.of(IMPORTACOES + "/previa", IMPORTACOES)) {
            recusou(enviarArquivo(rota, arquivo, campos("contaId", 1), tokenAna), "layout");
            recusou(enviarArquivo(rota, arquivo, campos("layout", layout()), tokenAna), "contaId");
            recusou(enviarArquivo(rota, arquivo, null, tokenAna), "dados");
        }
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "ck_perfis_separador, TAB, VIRGULA, 0, 1, 2, -, -",
        "ck_perfis_separador_decimal, VIRGULA, VAZIO, 0, 1, 2, -, -",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, -1, 1, 2, -, -",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 50, 1, 2, -, -",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, -1, 2, -, -",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, 50, 2, -, -",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, 1, -1, -, -",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, 1, 50, -, -",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, 1, -, -1, 3",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, 1, -, 50, 3",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, 1, -, 2, -1",
        "ck_perfis_faixa_das_colunas, VIRGULA, PONTO, 0, 1, -, 2, 50",
        "ck_perfis_valor_ou_par, VIRGULA, PONTO, 0, 1, -, -, -",
        "ck_perfis_valor_ou_par, VIRGULA, PONTO, 0, 1, -, 2, -",
        "ck_perfis_valor_ou_par, VIRGULA, PONTO, 0, 1, -, -, 2",
        "ck_perfis_valor_ou_par, VIRGULA, PONTO, 0, 1, 2, 3, -",
        "ck_perfis_valor_ou_par, VIRGULA, PONTO, 0, 1, 2, -, 3",
        "ck_perfis_valor_ou_par, VIRGULA, PONTO, 0, 1, 2, 3, 4",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 1, 1, 2, -, -",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 0, 1, 0, -, -",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 0, 1, 1, -, -",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 0, 1, -, 0, 3",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 0, 1, -, 1, 3",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 0, 1, -, 2, 0",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 0, 1, -, 2, 1",
        "ck_perfis_colunas_distintas, VIRGULA, PONTO, 0, 1, -, 2, 2"
    })
    void oBancoDeveRecusarLayoutIncoerente(String restricao, String separador, String decimal, int data, int descricao,
            Integer valor, Integer debito, Integer credito) {
        viola(restricao, () -> inserir(ana.getId(), "Aurora", separador, decimal, data, descricao, valor, debito,
                credito));
    }

    @Test
    void oBancoDeveAceitarOsLimitesERecusarNomeRepetidoOuDonoInexistente() {
        inserir(ana.getId(), "Valor", "PONTO_E_VIRGULA", "VIRGULA", 0, 49, 48, null, null);
        inserir(ana.getId(), "Par", "VIRGULA", "PONTO", 49, 0, null, 1, 48);

        viola("uk_perfis_usuario_nome", () -> inserir(ana.getId(), "PAR", "VIRGULA", "PONTO", 0, 1, 2, null, null));
        viola("fk_perfis_usuario", () -> inserir(ID_INEXISTENTE, "Par", "VIRGULA", "PONTO", 0, 1, 2, null, null));
        assertThat(contar("perfis_de_importacao")).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "ck_perfis_cabecalho|true|null|2|null|false",
        "ck_perfis_cabecalho|false|array['a']|2|null|false",
        "ck_perfis_tamanho_do_cabecalho|true|array[]::varchar[]|2|null|false",
        "ck_perfis_tamanho_do_cabecalho|true|array_fill('a'::varchar, array[51])|2|null|false",
        "ck_perfis_tamanho_do_cabecalho|true|array['a', null]|2|null|false",
        "ck_perfis_inverter_sinal|true|array['a']|null|2|true"
    })
    void oBancoDeveRecusarCabecalhoOuSinalIncoerente(String restricao, String temCabecalho, String cabecalho,
            String valor, String debito, String inverter) {
        viola(restricao, () -> jdbc.update("insert into perfis_de_importacao (usuario_id, nome, separador, "
                + "separador_decimal, coluna_data, coluna_descricao, tem_cabecalho, cabecalho, coluna_valor, "
                + "coluna_debito, coluna_credito, inverter_sinal, criado_em) values (?, 'x', 'VIRGULA', 'PONTO', 0, 1, "
                + String.join(", ", temCabecalho, cabecalho, valor, debito, debito + " + 1", inverter) + ", now())",
                ana.getId()));
    }

    /** Nomes com qualquer separador, aspas e chaves voltam iguais. */
    @Test
    void deveGuardarOsNomesDasColunasSemAmbiguidade() throws Exception {
        List<String> nomes = List.of("a;b", "a,b", "a|b", "{\"x\"}", "Coluna 5", "\\", "NULL", "Ação");
        Map<String, Object> pedido = campos("nome", "Aurora", "layout", layout(), "cabecalho", nomes);

        long id = idDe(pedir(POST, PERFIS, pedido));

        assertThat(JsonPath.<List<String>>read(corpo(pedir(GET, PERFIS + "/" + id, null)), "$.cabecalho"))
                .isEqualTo(nomes);
        assertThat(JsonPath.<List<String>>read(corpo(pedir(GET, PERFIS, null)), "$[0].cabecalho")).isEqualTo(nomes);
    }

    static Stream<Arguments> cabecalhosInvalidos() {
        return Stream.of(
                Arguments.of(true, null),
                Arguments.of(false, List.of("data")),
                Arguments.of(true, List.of()),
                Arguments.of(true, Collections.nCopies(51, "a")),
                Arguments.of(true, Arrays.asList("data", null)),
                Arguments.of(true, List.of("a".repeat(256))),
                Arguments.of(true, List.of("da\nta")));
    }

    @ParameterizedTest
    @MethodSource("cabecalhosInvalidos")
    void deveRecusarCabecalhoInvalido(boolean temCabecalho, List<String> cabecalho) throws Exception {
        long id = novoPerfil(ana, "Aurora");
        Map<String, Object> pedido =
                campos("nome", "Novo", "layout", layout("temCabecalho", temCabecalho), "cabecalho", cabecalho);

        recusou(pedir(POST, PERFIS, pedido), "cabecalho");
        recusou(pedir(PUT, PERFIS + "/" + id, pedido), "cabecalho");
        assertThat(nomes()).containsExactly("Aurora");
    }

    @Test
    void deveLimitarA50PerfisPorUsuario() throws Exception {
        for (int i = 0; i < 49; i++) {
            novoPerfil(ana, "Perfil " + i);
        }
        MockHttpServletResponse excedente = disputar(
                () -> perfis.criar(new PerfilRequest("Último", COM_VALOR, CABECALHO), ana.getId()),
                () -> pedir(POST, PERFIS, perfil("A mais", layout())));

        assertThat(excedente.getStatus()).isEqualTo(409);
        assertThat(corpo(excedente)).contains("Você já tem 50 perfis, o máximo permitido. Exclua um para criar outro.");
        assertThat(contar("perfis_de_importacao")).isEqualTo(50);

        // O teto é por usuário, não impede alterar e volta a permitir depois de uma exclusão.
        long primeiro = jdbc.queryForObject("select min(id) from perfis_de_importacao", Long.class);
        assertThat(executar(requisicao(POST, PERFIS, tokenBia, perfil("Aurora", layout()))).getStatus())
                .isEqualTo(201);
        assertThat(pedir(PUT, PERFIS + "/" + primeiro, perfil("Alterado", layout())).getStatus()).isEqualTo(200);
        assertThat(pedir(DELETE, PERFIS + "/" + primeiro, null).getStatus()).isEqualTo(204);
        assertThat(pedir(POST, PERFIS, perfil("Outro", layout())).getStatus()).isEqualTo(201);
    }

    private void inserir(long usuario, String nome, String separador, String decimal, int data, int descricao,
            Integer valor, Integer debito, Integer credito) {
        jdbc.update("insert into perfis_de_importacao (usuario_id, nome, separador, separador_decimal, tem_cabecalho, "
                + "coluna_data, coluna_descricao, coluna_valor, coluna_debito, coluna_credito, inverter_sinal, "
                + "cabecalho, criado_em) values (?, ?, ?, ?, true, ?, ?, ?, ?, ?, false, array['a'], now())",
                usuario, nome, separador, decimal, data, descricao, valor, debito, credito);
    }

    private static void viola(String restricao, ThrowingCallable acao) {
        DataIntegrityViolationException erro = catchThrowableOfType(DataIntegrityViolationException.class, acao);
        assertThat(erro).as(restricao).isNotNull();
        assertThat(Violacoes.da(erro, restricao)).as("%s em %s", restricao, erro.getMessage()).isTrue();
    }

    private MockHttpServletResponse pedir(HttpMethod metodo, String rota, Map<String, Object> corpo) throws Exception {
        return executar(corpo == null
                ? requisicao(metodo, rota, tokenAna) : requisicao(metodo, rota, tokenAna, corpo));
    }

    private List<String> nomes() {
        return jdbc.queryForList("select nome from perfis_de_importacao order by nome", String.class);
    }

    private static void conferir(MockHttpServletResponse resposta, long id, String nome, Map<String, Object> layout)
            throws Exception {
        assertThat(idDe(resposta)).isEqualTo(id);
        assertThat(JsonPath.<String>read(corpo(resposta), "$.nome")).isEqualTo(nome);
        assertThat(JsonPath.<Map<String, Object>>read(corpo(resposta), "$.layout"))
                .containsExactlyInAnyOrderEntriesOf(layout);
    }

    private static void conflito(MockHttpServletResponse resposta) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(409);
        assertThat(corpo(resposta)).contains("Você já tem um perfil com este nome.");
    }

    private static void recusou(MockHttpServletResponse resposta, String campo) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(400);
        assertThat(resposta.getContentType()).startsWith("application/problem+json");
        assertThat(corpo(resposta)).contains("\"erros\":[{\"campo\":\"" + campo + "\",\"mensagem\":\"");
    }
}
