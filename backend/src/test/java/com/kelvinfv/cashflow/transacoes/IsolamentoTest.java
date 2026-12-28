package com.kelvinfv.cashflow.transacoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.LongFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** A Bia tenta alcançar os dados da Ana por todas as rotas com dados do usuário. */
class IsolamentoTest extends TesteComTransacoes {

    private static final Set<String> ROTAS = Set.of(
            "GET /api/categorias", "POST /api/categorias", "GET /api/categorias/{id}", "PUT /api/categorias/{id}",
            "DELETE /api/categorias/{id}",
            "GET /api/regras", "POST /api/regras", "GET /api/regras/{id}", "PUT /api/regras/{id}",
            "DELETE /api/regras/{id}", "POST /api/regras/reaplicar",
            "GET /api/transacoes", "POST /api/transacoes", "GET /api/transacoes/{id}", "PUT /api/transacoes/{id}",
            "DELETE /api/transacoes/{id}",
            "POST /api/importacoes/analise", "POST /api/importacoes/previa", "POST /api/importacoes",
            "GET /api/importacoes/perfis", "POST /api/importacoes/perfis", "GET /api/importacoes/perfis/{id}",
            "PUT /api/importacoes/perfis/{id}", "DELETE /api/importacoes/perfis/{id}",
            "GET /api/orcamentos", "POST /api/orcamentos", "PUT /api/orcamentos/{id}", "DELETE /api/orcamentos/{id}",
            "POST /api/orcamentos/copiar",
            "GET /api/metas", "POST /api/metas", "GET /api/metas/{id}", "PUT /api/metas/{id}", "DELETE /api/metas/{id}",
            "GET /api/relatorios/resumo", "GET /api/relatorios/gastos-por-categoria", "GET /api/relatorios/evolucao",
            "GET /api/relatorios/maiores-estabelecimentos");

    private static final Set<String> COM_ARQUIVO = Set.of(IMPORTACOES + "/previa", IMPORTACOES);

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapeamentos;

    private long contaDaAna;
    private long categoriaDaAna;
    private long regraDaAna;
    private long transacaoDaAna;
    private long perfilDaAna;
    private long orcamentoDaAna;
    private long metaDaAna;
    private long contaDaBia;
    private long categoriaDaBia;
    private long regraDaBia;
    private long transacaoDaBia;

    @BeforeEach
    void criarDados() {
        contaDaAna = novaConta(ana, "Conta secreta");
        categoriaDaAna = novaCategoria(ana, "Categoria secreta");
        regraDaAna = novaRegra(ana, "regra secreta", categoriaDaAna, 1);
        transacaoDaAna = novaTransacao(ana, contaDaAna, "Transação secreta", categoriaDaAna, false);
        perfilDaAna = novoPerfil(ana, "Perfil secreto");
        orcamentoDaAna = novoOrcamento(ana, categoriaDaAna, DIA.withDayOfMonth(1), 5000);
        metaDaAna = novaMeta(ana, "Meta secreta", 10_000, 0, DIA);
        contaDaBia = novaConta(bia, "Banco");
        categoriaDaBia = novaCategoria(bia, "Mercado");
        regraDaBia = novaRegra(bia, "feira", categoriaDaBia, 1);
        transacaoDaBia = novaTransacao(bia, contaDaBia, "Feira", null, false);
    }

    /** Um pedido da Bia com um id que pode ser da Ana ou não existir. */
    private record Tentativa(String nome, HttpMethod metodo, String mensagem, LongFunction<String> rota,
            LongFunction<Map<String, Object>> corpo, ToId alvo) {

        @Override
        public String toString() {
            return nome;
        }
    }

    @FunctionalInterface
    private interface ToId {
        long de(IsolamentoTest teste);
    }

    static Stream<Tentativa> tentativas() {
        String categoria = "Categoria não encontrada.";
        String regra = "Regra não encontrada.";
        String transacao = "Transação não encontrada.";
        String conta = "Conta não encontrada.";
        String perfil = "Perfil não encontrado.";
        String orcamento = "Orçamento não encontrado.";
        String meta = "Meta não encontrada.";
        LongFunction<Map<String, Object>> semCorpo = id -> null;
        LongFunction<Map<String, Object>> novoNome = id -> campos("nome", "Invadida");
        LongFunction<Map<String, Object>> importacao = id -> campos("contaId", id, "layout", layout());
        return Stream.of(
                new Tentativa("ler categoria", GET, categoria, id -> CATEGORIAS + "/" + id, semCorpo,
                        t -> t.categoriaDaAna),
                new Tentativa("alterar categoria", PUT, categoria, id -> CATEGORIAS + "/" + id, novoNome,
                        t -> t.categoriaDaAna),
                new Tentativa("apagar categoria", DELETE, categoria, id -> CATEGORIAS + "/" + id, semCorpo,
                        t -> t.categoriaDaAna),
                new Tentativa("ler regra", GET, regra, id -> REGRAS + "/" + id, semCorpo, t -> t.regraDaAna),
                new Tentativa("apagar regra", DELETE, regra, id -> REGRAS + "/" + id, semCorpo, t -> t.regraDaAna),
                new Tentativa("ler transação", GET, transacao, id -> TRANSACOES + "/" + id, semCorpo,
                        t -> t.transacaoDaAna),
                new Tentativa("alterar transação", PUT, transacao, id -> TRANSACOES + "/" + id,
                        id -> campos("descricao", "Invadida"), t -> t.transacaoDaAna),
                new Tentativa("apagar transação", DELETE, transacao, id -> TRANSACOES + "/" + id, semCorpo,
                        t -> t.transacaoDaAna),
                new Tentativa("criar regra com categoria", POST, categoria, id -> REGRAS,
                        id -> campos("texto", "a", "prioridade", 1, "categoriaId", id), t -> t.categoriaDaAna),
                new Tentativa("criar transação na conta", POST, conta, id -> TRANSACOES,
                        id -> campos("contaId", id, "data", "2031-03-10", "descricao", "a", "valorCentavos", 1),
                        t -> t.contaDaAna),
                new Tentativa("filtrar por conta", GET, conta, id -> TRANSACOES + "?contaId=" + id, semCorpo,
                        t -> t.contaDaAna),
                new Tentativa("filtrar por categoria", GET, categoria, id -> TRANSACOES + "?categoriaId=" + id,
                        semCorpo, t -> t.categoriaDaAna),
                // Com transações, a conta própria daria 409: a alheia não pode revelar isso.
                new Tentativa("apagar conta com transações", DELETE, conta, id -> CONTAS + "/" + id, semCorpo,
                        t -> t.contaDaAna),
                new Tentativa("ler perfil", GET, perfil, id -> PERFIS + "/" + id, semCorpo, t -> t.perfilDaAna),
                new Tentativa("alterar perfil", PUT, perfil, id -> PERFIS + "/" + id,
                        id -> perfil("Invadido", layout()), t -> t.perfilDaAna),
                new Tentativa("apagar perfil", DELETE, perfil, id -> PERFIS + "/" + id, semCorpo,
                        t -> t.perfilDaAna),
                new Tentativa("prever na conta", POST, conta, id -> IMPORTACOES + "/previa", importacao,
                        t -> t.contaDaAna),
                new Tentativa("importar na conta", POST, conta, id -> IMPORTACOES, importacao, t -> t.contaDaAna),
                new Tentativa("criar orçamento com categoria", POST, categoria, id -> ORCAMENTOS,
                        id -> campos("mes", "2031-04", "categoriaId", id, "limiteCentavos", 1), t -> t.categoriaDaAna),
                // No mês em que a Ana já tem orçamento, um 409 revelaria que ele existe.
                new Tentativa("repetir orçamento com categoria", POST, categoria, id -> ORCAMENTOS,
                        id -> campos("mes", "2031-03", "categoriaId", id, "limiteCentavos", 1), t -> t.categoriaDaAna),
                new Tentativa("alterar orçamento", PUT, orcamento, id -> ORCAMENTOS + "/" + id,
                        id -> campos("limiteCentavos", 1), t -> t.orcamentoDaAna),
                new Tentativa("apagar orçamento", DELETE, orcamento, id -> ORCAMENTOS + "/" + id, semCorpo,
                        t -> t.orcamentoDaAna),
                new Tentativa("ler meta", GET, meta, id -> METAS + "/" + id, semCorpo, t -> t.metaDaAna),
                new Tentativa("alterar meta", PUT, meta, id -> METAS + "/" + id,
                        id -> campos("nome", "Invadida", "valorAlvoCentavos", 1, "valorGuardadoCentavos", 0,
                                "prazo", "2031-03-10"), t -> t.metaDaAna),
                new Tentativa("apagar meta", DELETE, meta, id -> METAS + "/" + id, semCorpo, t -> t.metaDaAna));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tentativas")
    void deveDevolver404IgualAoDeInexistente(Tentativa tentativa) throws Exception {
        conferir404Identico(tentativa.metodo(), tentativa.mensagem(), tentativa.rota(), tentativa.corpo(),
                tentativa.alvo().de(this));
    }

    /** Estes pedidos misturam um recurso da própria Bia com um id da Ana, ou o contrário. */
    @Test
    void deveDevolver404IgualQuandoSoUmDosIdsEAlheio() throws Exception {
        conferir404Identico(PUT, "Regra não encontrada.", id -> REGRAS + "/" + id,
                id -> campos("texto", "a", "prioridade", 1, "categoriaId", categoriaDaBia), regraDaAna);
        conferir404Identico(PUT, "Categoria não encontrada.", id -> REGRAS + "/" + regraDaBia,
                id -> campos("texto", "a", "prioridade", 1, "categoriaId", id), categoriaDaAna);
        conferir404Identico(PUT, "Categoria não encontrada.", id -> TRANSACOES + "/" + transacaoDaBia,
                id -> campos("descricao", "a", "categoriaId", id), categoriaDaAna);
        conferir404Identico(POST, "Categoria não encontrada.", id -> TRANSACOES,
                id -> campos("contaId", contaDaBia, "data", "2031-03-10", "descricao", "a", "valorCentavos", 1,
                        "categoriaId", id), categoriaDaAna);
    }

    @Test
    void deveListarSoOsPropriosDados() throws Exception {
        mvc.perform(requisicao(GET, CATEGORIAS, tokenBia)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nome", contains("Mercado")));
        mvc.perform(requisicao(GET, REGRAS, tokenBia)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].texto", contains("feira")));
        mvc.perform(requisicao(GET, TRANSACOES, tokenBia)).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[*].descricao", contains("Feira")))
                .andExpect(jsonPath("$.totalItens").value(1));
        mvc.perform(requisicao(GET, TRANSACOES + "?texto=secreta", tokenBia)).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens", hasSize(0)))
                .andExpect(jsonPath("$.totalItens").value(0));
        mvc.perform(requisicao(GET, PERFIS, tokenBia)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    /** No mesmo mês, a Ana tem orçamento, meta e gasto, e a Bia só o gasto de R$ 10,00 da "Feira". */
    @Test
    void naoDeveSomarNemCopiarDadosDeOutroUsuario() throws Exception {
        String mes = "?mes=2031-03";
        assertThat(corpo(pedir(GET, ORCAMENTOS + mes, null))).isEqualTo("[]");
        assertThat(corpo(pedir(GET, METAS, null))).isEqualTo("[]");
        assertThat(corpo(pedir(POST, ORCAMENTOS + "/copiar", campos("mes", "2031-04")))).isEqualTo("{\"copiados\":0}");
        assertThat(corpo(pedir(GET, RELATORIOS + "/resumo" + mes, null))).contains("\"despesasCentavos\":1000,");
        for (String relatorio : List.of("/gastos-por-categoria", "/evolucao", "/maiores-estabelecimentos")) {
            assertThat(corpo(pedir(GET, RELATORIOS + relatorio + mes, null))).as(relatorio)
                    .contains("1000").doesNotContain("2000").doesNotContainIgnoringCase("secreta");
        }
    }

    /** O perfil da Ana tem o cabeçalho do arquivo, e as regras e transações dela casam com ele. */
    @Test
    void naoDeveUsarDadosDeOutroUsuarioNaImportacao() throws Exception {
        byte[] arquivo = extrato("10/03/2031;Transação secreta;-10,00", "10/03/2031;Regra secreta;-5,00");

        assertThat(corpo(enviarArquivo(IMPORTACOES + "/analise", arquivo, null, tokenAna)))
                .contains("\"perfilId\":" + perfilDaAna);
        assertThat(corpo(enviarArquivo(IMPORTACOES + "/analise", arquivo, null, tokenBia)))
                .contains("\"perfilId\":null");
        Map<String, Object> pedido = campos("contaId", contaDaBia, "layout", layout());
        assertThat(corpo(enviarArquivo(IMPORTACOES + "/previa", arquivo, pedido, tokenBia)))
                .contains("\"novas\":2,\"duplicadas\":0").contains("\"categoria\":null")
                .doesNotContain("Categoria secreta");
    }

    @Test
    void deveIgnorarODonoEnviadoNoCorpo() throws Exception {
        List<String> daAna = linhasDaAna();

        long categoria = idDe(criar(CATEGORIAS, campos("nome", "Nova", "usuarioId", ana.getId())));
        long regra = idDe(criar(REGRAS, campos("texto", "a", "prioridade", 1, "categoriaId", categoriaDaBia,
                "usuarioId", ana.getId())));
        long perfil = idDe(criar(PERFIS, campos("nome", "Novo", "layout", layout(),
                "cabecalho", List.of("data", "descricao", "valor"), "usuarioId", ana.getId())));
        assertThat(enviarArquivo(IMPORTACOES, extrato("01/12/2026;Importada;1,00"), campos("contaId", contaDaBia,
                "layout", layout(), "usuarioId", ana.getId()), tokenBia).getStatus()).isEqualTo(201);
        long transacao = idDe(criar(TRANSACOES, campos("contaId", contaDaBia, "data", "2031-03-10",
                "descricao", "Nova", "valorCentavos", 1, "usuarioId", ana.getId())));

        assertThat(linha("categorias", categoria)).containsEntry("usuario_id", bia.getId());
        assertThat(linha("regras", regra)).containsEntry("usuario_id", bia.getId());
        assertThat(linha("transacoes", transacao)).containsEntry("usuario_id", bia.getId());
        assertThat(linha("perfis_de_importacao", perfil)).containsEntry("usuario_id", bia.getId());
        assertThat(jdbc.queryForObject("select usuario_id from transacoes where descricao = 'Importada'", Long.class))
                .isEqualTo(bia.getId());
        assertThat(linhasDaAna()).isEqualTo(daAna);
    }

    @Test
    void deveExigirTokenEmTodasAsRotas() throws Exception {
        List<String> antes = fotografiaDoBanco();

        for (String rota : ROTAS) {
            String[] partes = rota.replace("{id}", "1").split(" ");
            assertThat(executar(requisicao(HttpMethod.valueOf(partes[0]), partes[1], null, campos())).getStatus())
                    .as(rota).isEqualTo(401);
        }

        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** A rota do visitante só existe com o perfil demo (veja VisitanteTest). Aqui ela não pode criar ninguém. */
    @Test
    void naoDeveExistirARotaDeVisitanteSemOPerfilDemo() throws Exception {
        List<String> antes = fotografiaDoBanco();

        for (String token : new String[] {null, tokenBia}) {
            MockHttpServletResponse resposta = executar(requisicao(POST, "/api/auth/visitante", token));
            assertThat(resposta.getStatus()).isEqualTo(404);
            assertThat(resposta.getContentType()).startsWith("application/problem+json");
        }

        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** Se uma rota nova aparecer, este teste lembra de incluí-la nos casos acima. A reaplicação tem teste próprio. */
    @Test
    void deveConhecerTodasAsRotasDosModulosNovos() {
        Set<String> existentes = new TreeSet<>();
        mapeamentos.getHandlerMethods().forEach((mapeamento, metodo) -> {
            String pacote = metodo.getBeanType().getPackageName();
            if (pacote.endsWith(".categorias") || pacote.endsWith(".transacoes")
                    || pacote.endsWith(".importacao") || pacote.endsWith(".orcamentos")
                    || pacote.endsWith(".demo") || pacote.endsWith(".metas") || pacote.endsWith(".relatorios")) {
                mapeamento.getMethodsCondition().getMethods().forEach(verbo -> mapeamento.getPatternValues()
                        .forEach(caminho -> existentes.add(verbo + " " + caminho)));
            }
        });
        assertThat(existentes).isEqualTo(new TreeSet<>(ROTAS));
    }

    private void conferir404Identico(HttpMethod metodo, String mensagem, LongFunction<String> rota,
            LongFunction<Map<String, Object>> corpo, long idAlheio) throws Exception {
        List<String> antes = fotografiaDoBanco();

        MockHttpServletResponse alheio = pedir(metodo, rota.apply(idAlheio), corpo.apply(idAlheio));
        MockHttpServletResponse inexistente = pedir(metodo, rota.apply(ID_INEXISTENTE), corpo.apply(ID_INEXISTENTE));

        assertThat(alheio.getStatus()).isEqualTo(404);
        assertThat(inexistente.getStatus()).isEqualTo(404);
        assertThat(corpo(alheio)).contains(mensagem).doesNotContainIgnoringCase("secreta");
        // O "instance" repete a URL pedida; fora o id que o próprio cliente enviou, tudo tem de ser igual.
        assertThat(corpo(alheio).replace("/" + idAlheio + "\"", "/ID\""))
                .isEqualTo(corpo(inexistente).replace("/" + ID_INEXISTENTE + "\"", "/ID\""));
        assertThat(cabecalhos(alheio)).isEqualTo(cabecalhos(inexistente));
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    private MockHttpServletResponse pedir(HttpMethod metodo, String rota, Map<String, Object> corpo) throws Exception {
        if (COM_ARQUIVO.contains(rota)) {
            return enviarArquivo(rota, extrato("01/12/2026;Invadida;1,00"), corpo, tokenBia);
        }
        return executar(corpo == null
                ? requisicao(metodo, rota, tokenBia) : requisicao(metodo, rota, tokenBia, corpo));
    }

    private MockHttpServletResponse criar(String rota, Map<String, Object> corpo) throws Exception {
        MockHttpServletResponse resposta = pedir(POST, rota, corpo);
        assertThat(resposta.getStatus()).isEqualTo(201);
        return resposta;
    }

    private List<String> linhasDaAna() {
        return fotografiaDoBanco().stream()
                .filter(linha -> linha.contains("\"usuario_id\": " + ana.getId() + ",")).toList();
    }
}
