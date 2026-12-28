package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.contas.TipoConta;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Um visitante não alcança o outro, não vira usuário comum, e a gravação dele é tudo ou nada. */
class IsolamentoDosVisitantesTest extends TesteDaDemo {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapeamentos;

    @Autowired
    private GravacaoDoVisitante gravacao;

    /** As rotas com {id} vêm do próprio Spring, então uma rota nova entra aqui sozinha. */
    @Test
    void deveDevolver404EmTodasAsRotasComIdDeOutroVisitante() throws Exception {
        Sessao dono = novaSessao();
        Sessao curioso = novaSessao();
        long perfil = novoPerfil(usuarios.findById(dono.id()).orElseThrow(), "Banco");
        Map<String, Long> ids = new LinkedHashMap<>();
        for (String rota : List.of(CONTAS, CATEGORIAS, REGRAS, METAS)) {
            ids.put(rota, primeiroId(ler(rota, dono.token()), "$[0].id"));
        }
        ids.put(ORCAMENTOS, primeiroId(ler(ORCAMENTOS + "?mes=2031-03", dono.token()), "$[0].id"));
        ids.put(TRANSACOES, primeiroId(ler(TRANSACOES, dono.token()), "$.itens[0].id"));
        ids.put(PERFIS, perfil);
        long categoriaDoCurioso = primeiroId(ler(CATEGORIAS, curioso.token()), "$[0].id");
        Map<String, Map<String, Object>> alteracoes = Map.of(
                CONTAS, campos("nome", "Invadida", "tipo", "CORRENTE"),
                CATEGORIAS, campos("nome", "Invadida"),
                REGRAS, campos("texto", "invadida", "prioridade", 1, "categoriaId", categoriaDoCurioso),
                TRANSACOES, campos("descricao", "Invadida"),
                PERFIS, perfil("Invadido", layout()),
                ORCAMENTOS, campos("limiteCentavos", 1),
                METAS, campos("nome", "Invadida", "valorAlvoCentavos", 1, "valorGuardadoCentavos", 0,
                        "prazo", "2031-12-31"));
        List<String> antes = fotografiaDoBanco();

        TreeSet<String> rotas = rotasComId();
        assertThat(rotas).hasSize(20);
        for (String rota : rotas) {
            HttpMethod metodo = HttpMethod.valueOf(rota.split(" ")[0]);
            String base = rota.split(" ")[1].replace("/{id}", "");
            String caminho = base + "/" + ids.get(base);
            MockHttpServletResponse resposta = executar(metodo == HttpMethod.PUT
                    ? requisicao(metodo, caminho, curioso.token(), alteracoes.get(base))
                    : requisicao(metodo, caminho, curioso.token()));
            assertThat(resposta.getStatus()).as("%s: %s", rota, corpo(resposta)).isEqualTo(404);
        }
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    @Test
    void naoDeveUsarContaNemCategoriaDeOutroVisitante() throws Exception {
        Sessao dono = novaSessao();
        Sessao curioso = novaSessao();
        long conta = primeiroId(ler(CONTAS, dono.token()), "$[0].id");
        long categoria = primeiroId(ler(CATEGORIAS, dono.token()), "$[0].id");
        long contaDoCurioso = primeiroId(ler(CONTAS, curioso.token()), "$[0].id");
        byte[] arquivo = extrato("10/03/2031;Pix;1,00");
        List<String> antes = fotografiaDoBanco();

        List<MockHttpServletResponse> respostas = List.of(
                executar(requisicao(GET, TRANSACOES + "?contaId=" + conta, curioso.token())),
                executar(requisicao(GET, TRANSACOES + "?categoriaId=" + categoria, curioso.token())),
                criar(TRANSACOES, lancamento(conta, null), curioso),
                criar(TRANSACOES, lancamento(contaDoCurioso, categoria), curioso),
                criar(REGRAS, campos("texto", "a", "prioridade", 1, "categoriaId", categoria), curioso),
                criar(ORCAMENTOS, campos("mes", "2031-03", "categoriaId", categoria, "limiteCentavos", 1), curioso),
                enviarArquivo(IMPORTACOES, arquivo, campos("contaId", conta, "layout", layout()), curioso.token()),
                enviarArquivo(IMPORTACOES + "/previa", arquivo, campos("contaId", conta, "layout", layout()),
                        curioso.token()));

        assertThat(respostas).extracting(MockHttpServletResponse::getStatus).containsOnly(404);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** Nem listas, nem relatórios, nem a cópia ou a reaplicação de um mudam com o que o outro faz. */
    @Test
    void naoDeveMudarNadaParaUmVisitanteQuandoOOutroMexe() throws Exception {
        Sessao quieto = novaSessao();
        List<String> rotas = List.of(CONTAS, CATEGORIAS, REGRAS, METAS, PERFIS, TRANSACOES + "?tamanho=100",
                ORCAMENTOS + "?mes=2031-03", ORCAMENTOS + "?mes=2031-04", RELATORIOS + "/resumo?mes=2031-03",
                RELATORIOS + "/evolucao?mes=2031-03", RELATORIOS + "/gastos-por-categoria?mes=2031-03",
                RELATORIOS + "/maiores-estabelecimentos?mes=2031-03");
        List<String> antes = new ArrayList<>();
        for (String rota : rotas) {
            antes.add(ler(rota, quieto.token()));
        }

        Sessao ativo = novaSessao();
        long conta = primeiroId(ler(CONTAS, ativo.token()), "$[0].id");
        long categoria = primeiroId(ler(CATEGORIAS, ativo.token()), "$[0].id");
        assertThat(criar(TRANSACOES, lancamento(conta, categoria), ativo).getStatus()).isEqualTo(201);
        assertThat(criar(REGRAS, campos("texto", "a", "prioridade", 0, "categoriaId", categoria), ativo).getStatus())
                .isEqualTo(201);
        assertThat(criar(PERFIS, perfil("Banco", layout()), ativo).getStatus()).isEqualTo(201);
        assertThat(corpo(criar(ORCAMENTOS + "/copiar", campos("mes", "2031-04"), ativo)))
                .isEqualTo("{\"copiados\":5}");
        assertThat(executar(requisicao(POST, REGRAS + "/reaplicar", ativo.token())).getStatus()).isEqualTo(200);

        for (int i = 0; i < rotas.size(); i++) {
            assertThat(ler(rotas.get(i), quieto.token())).as(rotas.get(i)).isEqualTo(antes.get(i));
        }
    }

    /** O e-mail interno não abre nenhuma porta: nem com a "senha" gravada, nem parecendo diferente de quem não existe. */
    @Test
    void deveResponderAoLoginDoVisitanteComoAoDeQuemNaoExiste() throws Exception {
        String email = novaSessao().email();
        MockHttpServletResponse semCadastro = login("ninguem@demo.invalid", "!");
        assertThat(semCadastro.getStatus()).isEqualTo(401);

        for (String senha : List.of("!", " ", "senha-ficticia-1", "!".repeat(73))) {
            for (String escrito : List.of(email, " " + email.toUpperCase() + " ")) {
                MockHttpServletResponse resposta = login(escrito, senha);
                assertThat(corpo(resposta)).isEqualTo(corpo(semCadastro));
                assertThat(cabecalhos(resposta)).isEqualTo(cabecalhos(semCadastro));
            }
        }
    }

    @Test
    void naoDeveTomarOEmailDoVisitanteNemCriarVisitantePeloCadastro() throws Exception {
        String email = novaSessao().email();
        List<String> antes = fotografiaDoBanco();

        for (String escrito : List.of(email, email.toUpperCase())) {
            assertThat(cadastrar(escrito).getStatus()).isEqualTo(409);
        }
        assertThat(fotografiaDoBanco()).isEqualTo(antes);

        MockHttpServletResponse comum = cadastrar("outra@exemplo.test");
        assertThat(comum.getStatus()).isEqualTo(201);
        assertThat(JsonPath.<Boolean>read(corpo(comum), "$.usuario.visitante")).isFalse();
        assertThat(visitantes()).isEqualTo(1);
    }

    /** Cada caso quebra em uma etapa diferente. A última, a das transações, já tem todo o resto gravado. */
    @Test
    void naoDeveDeixarSobraQuandoAGravacaoFalhaNoMeio() {
        DadosDeExemplo bons = GeradorDeExemplo.gerar(DIA, 1);
        DadosDeExemplo.Transacao zerada = new DadosDeExemplo.Transacao(DIA, "Pix", 0, "Banco Aurora", null, false);
        List<DadosDeExemplo> ruins = List.of(
                new DadosDeExemplo(List.of(new DadosDeExemplo.Conta("x".repeat(61), TipoConta.CORRENTE)),
                        bons.regras(), bons.transacoes(), bons.orcamentos(), bons.metas()),
                new DadosDeExemplo(bons.contas(), List.of(new DadosDeExemplo.Regra("", "Mercado", 1)),
                        bons.transacoes(), bons.orcamentos(), bons.metas()),
                new DadosDeExemplo(bons.contas(), bons.regras(), bons.transacoes(),
                        List.of(new DadosDeExemplo.Orcamento(LocalDate.of(2031, 3, 1), "Mercado", 0)), bons.metas()),
                new DadosDeExemplo(bons.contas(), bons.regras(), bons.transacoes(), bons.orcamentos(),
                        List.of(new DadosDeExemplo.Meta("Meta", 0, 0, DIA))),
                new DadosDeExemplo(bons.contas(), bons.regras(), List.of(bons.transacoes().getFirst(), zerada),
                        bons.orcamentos(), bons.metas()));
        List<String> antes = fotografiaDoBanco();

        for (int i = 0; i < ruins.size(); i++) {
            DadosDeExemplo dados = ruins.get(i);
            assertThatThrownBy(() -> gravacao.gravar(Usuario.visitante(relogio.instant()), dados)).as("caso " + i)
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(fotografiaDoBanco()).as("caso " + i).isEqualTo(antes);
        }
    }

    @Test
    void naoDeveDeixarSobraQuandoOBancoRecusaOPedido() throws Exception {
        List<String> antes = fotografiaDoBanco();

        MockHttpServletResponse resposta = comEsperaCurta(() -> responderDurante(
                () -> jdbc.execute("lock table transacoes in share mode"), this::entrar));

        assertThat(resposta.getStatus()).isEqualTo(503);
        assertThat(corpo(resposta)).contains("A demonstração está ocupada agora.");
        assertThat(resposta.getContentType()).startsWith("application/problem+json");
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
        assertThat(entrar().getStatus()).isEqualTo(201);
    }

    private TreeSet<String> rotasComId() {
        TreeSet<String> rotas = new TreeSet<>();
        mapeamentos.getHandlerMethods().forEach((mapeamento, metodo) -> mapeamento.getPatternValues().stream()
                .filter(caminho -> caminho.startsWith("/api/") && caminho.contains("{"))
                .forEach(caminho -> mapeamento.getMethodsCondition().getMethods()
                        .forEach(verbo -> rotas.add(verbo + " " + caminho))));
        return rotas;
    }

    private MockHttpServletResponse login(String email, String senha) throws Exception {
        return executar(requisicao(POST, "/api/auth/login", null, Map.of("email", email, "senha", senha)));
    }

    /** Pede para ser visitante, o que a API ignora. */
    private MockHttpServletResponse cadastrar(String email) throws Exception {
        return executar(requisicao(POST, "/api/auth/cadastro", null,
                Map.of("nome", "Pessoa", "email", email, "senha", "senha-ficticia-1", "visitante", true)));
    }

    private MockHttpServletResponse criar(String rota, Map<String, Object> corpo, Sessao quem) throws Exception {
        return executar(requisicao(POST, rota, quem.token(), corpo));
    }

    private static Map<String, Object> lancamento(long conta, Long categoria) {
        return campos("contaId", conta, "data", "2031-03-10", "descricao", "Pix", "valorCentavos", -12345,
                "categoriaId", categoria);
    }

    private static long primeiroId(String json, String caminho) {
        return JsonPath.<Number>read(json, caminho).longValue();
    }
}
