package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.auth.Usuario;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;

/** O perfil demo é o que está em teste, então esta classe tem um contexto só dela. */
@ActiveProfiles("demo")
class VisitanteTest extends TesteComTransacoes {

    private static final String VISITANTE = "/api/auth/visitante";
    private static final List<String> TABELAS = List.of("contas", "categorias", "regras", "transacoes", "orcamentos",
            "metas");

    @Autowired
    private LimpezaDeVisitantes limpeza;

    @Test
    void deveEntrarComDadosProntosNoPainel() throws Exception {
        MockHttpServletResponse resposta = entrar();

        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(201);
        assertThat(JsonPath.<String>read(corpo(resposta), "$.expiraEm")).isEqualTo("2031-03-10T13:00:00Z");
        assertThat(JsonPath.<String>read(corpo(resposta), "$.usuario.nome")).isEqualTo("Visitante");
        assertThat(JsonPath.<Boolean>read(corpo(resposta), "$.usuario.visitante")).isTrue();
        String token = token(resposta);
        assertThat(JsonPath.<Boolean>read(ler("/api/auth/eu", token), "$.visitante")).isTrue();
        assertThat(JsonPath.<Boolean>read(ler("/api/auth/eu", tokenAna), "$.visitante")).isFalse();
        for (String mes : List.of("2031-02", "2031-03")) {
            assertThat(JsonPath.<List<String>>read(ler(ORCAMENTOS + "?mes=" + mes, token), "$[*].situacao"))
                    .contains("OK", "ATENCAO", "ESTOURADO");
        }
        assertThat(JsonPath.<Integer>read(ler(RELATORIOS + "/resumo?mes=2031-03", token), "$.despesasCentavos"))
                .isPositive();
        assertThat(JsonPath.<Integer>read(ler(TRANSACOES + "?semCategoria=true", token), "$.totalItens")).isPositive();
        assertThat(JsonPath.<Integer>read(corpo(executar(requisicao(POST, REGRAS + "/reaplicar", token))),
                "$.alteradas")).isZero();
    }

    @Test
    void naoDeveMostrarOsDadosDeUmVisitanteAOutro() throws Exception {
        String primeiro = token(entrar());
        String segundo = token(entrar());

        for (String rota : List.of(CONTAS, CATEGORIAS, REGRAS, METAS, ORCAMENTOS + "?mes=2031-03")) {
            List<Integer> doPrimeiro = JsonPath.read(ler(rota, primeiro), "$[*].id");
            List<Integer> doSegundo = JsonPath.read(ler(rota, segundo), "$[*].id");
            assertThat(doPrimeiro).as(rota).isNotEmpty().doesNotContainAnyElementsOf(doSegundo);
        }
        int transacao = JsonPath.read(ler(TRANSACOES, primeiro), "$.itens[0].id");
        assertThat(executar(requisicao(GET, TRANSACOES + "/" + transacao, segundo)).getStatus()).isEqualTo(404);
    }

    @Test
    void naoDeveEntrarPeloLoginNormal() throws Exception {
        String email = JsonPath.read(corpo(entrar()), "$.usuario.email");

        assertThat(email).endsWith("@demo.invalid");
        assertThat(executar(requisicao(POST, "/api/auth/login", null, Map.of("email", email, "senha", "!")))
                .getStatus()).isEqualTo(401);
    }

    @Test
    void deveApagarSoOsVisitantesVencidos() throws Exception {
        long contaDaAna = novaConta(ana, "Banco");
        novaTransacao(ana, contaDaAna, "Feira", novaCategoria(ana, "Mercado"), false);
        List<String> daAna = fotografiaDoBanco();
        entrar();
        relogio.avancar(Duration.ofHours(1));
        assertThat(limpeza.limpar()).as("ainda na folga").isZero();
        relogio.avancar(LimpezaDeVisitantes.FOLGA.plusSeconds(1));
        String novo = token(entrar());

        // Quem entra já limpa os vencidos.
        assertThat(jdbc.queryForObject("select count(*) from usuarios where visitante", Long.class)).isEqualTo(1);
        assertThat(limpeza.limpar()).isZero();
        assertThat(executar(requisicao(GET, "/api/auth/eu", novo)).getStatus()).isEqualTo(200);
        relogio.avancar(Duration.ofHours(2));
        limpeza.limpar();
        assertThat(fotografiaDoBanco()).isEqualTo(daAna);
    }

    @Test
    void deveLimparEmParaleloSemErro() throws Exception {
        novosVisitantes(50);
        relogio.avancar(Duration.ofHours(2));

        List<Integer> apagados = statusEmParalelo(4, limpeza::limpar);

        limpeza.limpar();
        assertThat(apagados.stream().mapToInt(Integer::intValue).sum()).isLessThanOrEqualTo(50);
        assertThat(contar("usuarios")).isEqualTo(2);
    }

    @Test
    void deveRecusarQuandoADemoEstaCheiaELiberarQuandoOsAntigosVencem() throws Exception {
        novosVisitantes(GravacaoDoVisitante.MAXIMO_DE_VISITANTES);

        MockHttpServletResponse cheia = entrar();
        assertThat(cheia.getStatus()).isEqualTo(503);
        assertThat(corpo(cheia))
                .contains("A demonstração está com o máximo de visitantes. Uma vaga abre em até 20 min");

        relogio.avancar(Duration.ofHours(2));
        assertThat(entrar().getStatus()).isEqualTo(201);
        assertThat(contar("usuarios")).isEqualTo(3);
    }

    @Test
    void naoDevePassarDoTetoComPedidosSimultaneos() throws Exception {
        novosVisitantes(GravacaoDoVisitante.MAXIMO_DE_VISITANTES - 2);

        List<Integer> status = statusEmParalelo(6, () -> entrar().getStatus());

        assertThat(status).containsExactly(201, 201, 503, 503, 503, 503);
        assertThat(contar("usuarios")).isEqualTo(GravacaoDoVisitante.MAXIMO_DE_VISITANTES + 2);
        for (String tabela : TABELAS) {
            assertThat(jdbc.queryForObject("select count(distinct usuario_id) from " + tabela, Long.class))
                    .as("o recusado não deixa restos em " + tabela).isEqualTo(2);
        }
    }

    @Test
    void deveLimitarVisitantesPorEndereco() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(entrar().getStatus()).isEqualTo(201);
        }

        MockHttpServletResponse excesso = entrar();

        assertThat(excesso.getStatus()).isEqualTo(429);
        assertThat(excesso.getHeader("Retry-After")).isEqualTo("3600");
        assertThat(entrarDe("198.51.100.7").getStatus()).isEqualTo(201);
    }

    @Test
    void deveTerTetosMenoresQueOsDeQuemTemCadastro() throws Exception {
        Usuario visitante = usuarios.saveAndFlush(Usuario.visitante(relogio.instant()));
        String token = tokenDe(visitante);
        long conta = novaConta(visitante, "Banco");
        jdbc.update("insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, "
                + "descricao_original, descricao_original_normalizada, valor_centavos, categoria_manual, criado_em) "
                + "select ?, ?, date '2031-03-01', 'x', 'X', 'x', 'X', 1, false, now() from generate_series(1, 650)",
                visitante.getId(), conta);

        MockHttpServletResponse recusada = executar(requisicao(POST, TRANSACOES, token, campos("contaId", conta,
                "data", "2031-03-10", "descricao", "Pix", "valorCentavos", 1)));

        assertThat(recusada.getStatus()).isEqualTo(409);
        assertThat(corpo(recusada)).contains("O máximo é de 650 transações por usuário");
        for (int i = 1; i < 20; i++) {
            novaConta(visitante, "Conta " + i);
        }
        assertThat(executar(requisicao(POST, CONTAS, token, campos("nome", "Mais uma", "tipo", "CORRENTE")))
                .getStatus()).isEqualTo(409);
    }

    private MockHttpServletResponse entrar() throws Exception {
        return executar(requisicao(POST, VISITANTE, null));
    }

    private MockHttpServletResponse entrarDe(String ip) throws Exception {
        return executar(requisicao(POST, VISITANTE, null).with(pedido -> {
            pedido.setRemoteAddr(ip);
            return pedido;
        }));
    }

    private void novosVisitantes(int quantidade) {
        usuarios.saveAllAndFlush(IntStream.range(0, quantidade)
                .mapToObj(i -> Usuario.visitante(relogio.instant())).toList());
    }

    private String ler(String rota, String token) throws Exception {
        MockHttpServletResponse resposta = executar(requisicao(GET, rota, token));
        assertThat(resposta.getStatus()).as("%s %s", rota, corpo(resposta)).isEqualTo(200);
        return corpo(resposta);
    }

    private static String token(MockHttpServletResponse resposta) throws Exception {
        return JsonPath.read(corpo(resposta), "$.token");
    }
}
