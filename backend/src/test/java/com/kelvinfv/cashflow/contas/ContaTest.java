package com.kelvinfv.cashflow.contas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import com.kelvinfv.cashflow.auth.Usuario;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

class ContaTest extends TesteDeIntegracao {

    private static final String ROTA = "/api/contas";
    private static final long ID_INEXISTENTE = Long.MAX_VALUE;

    @Autowired
    private ContaRepository contas;

    private Usuario ana;
    private String tokenAna;
    private String tokenBia;

    @BeforeEach
    void criarUsuarios() {
        ana = novoUsuario("ana@exemplo.test");
        tokenAna = tokenDe(ana);
        tokenBia = tokenDe(novoUsuario("bia@exemplo.test"));
    }

    @ParameterizedTest
    @EnumSource(TipoConta.class)
    void deveCriarContaEDevolverLocation(TipoConta tipo) throws Exception {
        MockHttpServletResponse resposta = criar(tokenAna, "  Banco Fictício ", tipo)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Banco Fictício"))
                .andExpect(jsonPath("$.tipo").value(tipo.name()))
                .andExpect(jsonPath("$.criadoEm").value("2031-03-10T12:00:00.123456Z"))
                .andReturn().getResponse();

        Number id = JsonPath.read(corpo(resposta), "$.id");
        assertThat(resposta.getHeader("Location")).isEqualTo(ROTA + "/" + id);
        mvc.perform(requisicao(GET, resposta.getHeader("Location"), tokenAna))
                .andExpect(status().isOk())
                .andExpect(content().json(corpo(resposta)));
        assertThat(contas.findAll()).singleElement().extracting(Conta::getUsuarioId).isEqualTo(ana.getId());
    }

    @Test
    void deveAlterarNomeETipo() throws Exception {
        long id = idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);

        alterar(tokenAna, id, "Carteira", TipoConta.CARTEIRA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nome").value("Carteira"))
                .andExpect(jsonPath("$.tipo").value("CARTEIRA"));

        conferirNoBanco(id, "Carteira", TipoConta.CARTEIRA);
    }

    @Test
    void deveAceitarAlteracaoQueMantemONome() throws Exception {
        long id = idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);

        alterar(tokenAna, id, "Banco", TipoConta.CARTAO).andExpect(status().isOk());
        alterar(tokenAna, id, "Banco", TipoConta.CARTAO).andExpect(status().isOk());

        conferirNoBanco(id, "Banco", TipoConta.CARTAO);
    }

    @Test
    void deveExcluirEDevolver404NaSegundaVez() throws Exception {
        long id = idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);
        long outra = idDeNova(tokenAna, "Outra", TipoConta.CORRENTE);

        mvc.perform(requisicao(DELETE, ROTA + "/" + id, tokenAna))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mvc.perform(requisicao(DELETE, ROTA + "/" + id, tokenAna)).andExpect(status().isNotFound());
        mvc.perform(requisicao(GET, ROTA + "/" + id, tokenAna)).andExpect(status().isNotFound());

        assertThat(contas.findAll()).singleElement().extracting(Conta::getId).isEqualTo(outra);
    }

    @Test
    void deveDevolver204E404QuandoExclusoesSaoSimultaneas() throws Exception {
        long id = idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);

        assertThat(statusEmParalelo(2, () -> executar(requisicao(DELETE, ROTA + "/" + id, tokenAna)).getStatus()))
                .containsExactly(204, 404);
    }

    @Test
    void deveListarSoAsPropriasEmOrdemDeNome() throws Exception {
        idDeNova(tokenAna, "Carteira", TipoConta.CARTEIRA);
        idDeNova(tokenBia, "Banco da Bia", TipoConta.CORRENTE);
        idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);

        mvc.perform(requisicao(GET, ROTA, tokenAna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nome", contains("Banco", "Carteira")));
        mvc.perform(requisicao(GET, ROTA, tokenBia))
                .andExpect(jsonPath("$[*].nome", contains("Banco da Bia")));
    }

    @Test
    void deveListarVazioQuandoNaoHaContas() throws Exception {
        idDeNova(tokenBia, "Banco da Bia", TipoConta.CORRENTE);

        mvc.perform(requisicao(GET, ROTA, tokenAna))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "PUT", "DELETE"})
    void deveDevolver404IgualAoDeInexistenteQuandoContaEDeOutroUsuario(String metodo) throws Exception {
        long idDaAna = idDeNova(tokenAna, "Banco da Ana", TipoConta.CORRENTE);

        MockHttpServletResponse alheia = acessar(metodo, idDaAna, tokenBia);
        MockHttpServletResponse inexistente = acessar(metodo, ID_INEXISTENTE, tokenBia);

        assertThat(alheia.getStatus()).isEqualTo(404);
        assertThat(alheia.getContentType()).startsWith("application/problem+json");
        assertThat(corpo(alheia)).contains("Conta não encontrada.").doesNotContain("Banco da Ana");
        assertThat(inexistente.getStatus()).isEqualTo(404);
        // O "instance" repete a URL pedida; fora o id que o próprio cliente enviou, tudo tem de ser igual.
        assertThat(corpo(alheia).replace(ROTA + "/" + idDaAna, ROTA + "/ID"))
                .isEqualTo(corpo(inexistente).replace(ROTA + "/" + ID_INEXISTENTE, ROTA + "/ID"));
        assertThat(cabecalhos(alheia)).isEqualTo(cabecalhos(inexistente));
        conferirNoBanco(idDaAna, "Banco da Ana", TipoConta.CORRENTE);
        assertThat(contas.count()).isEqualTo(1);
    }

    @Test
    void deveDevolver409QuandoCriaComNomeRepetido() throws Exception {
        idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);

        conflito(criar(tokenAna, " Banco ", TipoConta.CARTAO));
        conflito(criar(tokenAna, "\u00A0Banco\u2007", TipoConta.CARTAO));

        assertThat(contas.count()).isEqualTo(1);
    }

    @Test
    void deveCriarSoUmaQuandoPedidosSaoSimultaneos() throws Exception {
        assertThat(statusEmParalelo(4, () -> criar(tokenAna, "Banco", TipoConta.CORRENTE)
                .andReturn().getResponse().getStatus())).containsExactly(201, 409, 409, 409);
        assertThat(contas.count()).isEqualTo(1);
    }

    @Test
    void deveDevolver409QuandoAlteraParaNomeRepetido() throws Exception {
        idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);
        long id = idDeNova(tokenAna, "Carteira", TipoConta.CARTEIRA);

        conflito(alterar(tokenAna, id, "Banco", TipoConta.CARTAO));

        conferirNoBanco(id, "Carteira", TipoConta.CARTEIRA);
    }

    @Test
    void deveAceitarMesmoNomeParaUsuariosDiferentes() throws Exception {
        idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);
        idDeNova(tokenBia, "Banco", TipoConta.CORRENTE);

        assertThat(contas.count()).isEqualTo(2);
    }

    @Test
    void deveIgnorarIdEUsuarioEnviadosNoCorpo() throws Exception {
        MockHttpServletResponse resposta = executar(requisicao(POST, ROTA, tokenBia,
                Map.of("nome", "Banco", "tipo", "CORRENTE", "id", 1, "usuarioId", ana.getId())));

        assertThat(resposta.getStatus()).isEqualTo(201);
        assertThat(contas.findAll()).singleElement()
                .extracting(Conta::getUsuarioId).isNotEqualTo(ana.getId());
    }

    @Test
    void deveLimitarNomeA60Caracteres() throws Exception {
        criar(tokenAna, "a".repeat(61), TipoConta.CORRENTE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[*].campo", contains("nome")));
        criar(tokenAna, "a".repeat(60), TipoConta.CORRENTE).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\u00A0", "\u200B", "\u200D\u2060"})
    void deveRecusarNomeSemNadaVisivel(String nome) throws Exception {
        criar(tokenAna, nome, TipoConta.CORRENTE).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.erros[0].mensagem").value("Informe o nome da conta."));
        assertThat(contas.count()).isZero();
    }

    @Test
    void deveRecusarCaractereNulNoNome() throws Exception {
        long id = idDeNova(tokenAna, "Banco", TipoConta.CORRENTE);

        for (ResultActions resposta : new ResultActions[] {
                criar(tokenAna, "Ban\u0000co", TipoConta.CORRENTE),
                alterar(tokenAna, id, "Ban\u0000co", TipoConta.CORRENTE)}) {
            resposta.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.erros[*].campo", contains("nome")))
                    .andExpect(jsonPath("$.erros[0].mensagem").value("O nome da conta contém caracteres inválidos."));
        }
        assertThat(contas.count()).isEqualTo(1);
        conferirNoBanco(id, "Banco", TipoConta.CORRENTE);
    }

    private ResultActions criar(String token, String nome, TipoConta tipo) throws Exception {
        return mvc.perform(requisicao(POST, ROTA, token, Map.of("nome", nome, "tipo", tipo)));
    }

    private ResultActions alterar(String token, long id, String nome, TipoConta tipo) throws Exception {
        return mvc.perform(requisicao(PUT, ROTA + "/" + id, token, Map.of("nome", nome, "tipo", tipo)));
    }

    private long idDeNova(String token, String nome, TipoConta tipo) throws Exception {
        MockHttpServletResponse resposta = criar(token, nome, tipo)
                .andExpect(status().isCreated()).andExpect(header().exists("Location")).andReturn().getResponse();
        return JsonPath.<Number>read(corpo(resposta), "$.id").longValue();
    }

    private MockHttpServletResponse acessar(String metodo, long id, String token) throws Exception {
        String rota = ROTA + "/" + id;
        return executar("PUT".equals(metodo)
                ? requisicao(PUT, rota, token, Map.of("nome", "Invadida", "tipo", "CARTAO"))
                : requisicao(HttpMethod.valueOf(metodo), rota, token));
    }

    private static void conflito(ResultActions resposta) throws Exception {
        resposta.andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Você já tem uma conta com este nome."));
    }

    private void conferirNoBanco(long id, String nome, TipoConta tipo) {
        Conta conta = contas.findById(id).orElseThrow();
        assertThat(conta.getNome()).isEqualTo(nome);
        assertThat(conta.getTipo()).isEqualTo(tipo);
        assertThat(conta.getUsuarioId()).isEqualTo(ana.getId());
    }
}
