package com.kelvinfv.cashflow.transacoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

class ListagemDeTransacoesTest extends TesteComTransacoes {

    @Autowired
    private EntityManagerFactory fabrica;

    @Autowired
    private PlatformTransactionManager gerenciador;

    private long banco;
    private long carteira;
    private long mercado;
    private long lazer;

    @BeforeEach
    void criarContasECategorias() {
        banco = novaConta(ana, "Banco");
        carteira = novaConta(ana, "Carteira");
        mercado = novaCategoria(ana, "Mercado");
        lazer = novaCategoria(ana, "Lazer");
    }

    @Test
    void deveDevolverPaginaVaziaQuandoNaoHaTransacoes() throws Exception {
        novaTransacao(bia, novaConta(bia, "Banco"), "Da Bia", null, false);

        listar().andExpect(status().isOk())
                .andExpect(jsonPath("$.itens", hasSize(0)))
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.tamanho").value(20))
                .andExpect(jsonPath("$.totalItens").value(0))
                .andExpect(jsonPath("$.totalPaginas").value(0));
    }

    @Test
    void deveIncluirOsDoisLimitesDeData() throws Exception {
        long antes = noDia(9);
        long inicio = noDia(10);
        long meio = noDia(11);
        long fim = noDia(12);
        long depois = noDia(13);

        encontra(List.of(depois, fim, meio, inicio), "de", "2031-03-10");
        encontra(List.of(fim, meio, inicio, antes), "ate", "2031-03-12");
        encontra(List.of(fim, meio, inicio), "de", "2031-03-10", "ate", "2031-03-12");
        encontra(List.of(inicio), "de", "2031-03-10", "ate", "2031-03-10");
        encontra(List.of(), "de", "2031-03-14");
    }

    @Test
    void deveFiltrarPorContaEPorCategoria() throws Exception {
        long noBanco = novaTransacao(ana, banco, "Feira", mercado, false);
        long naCarteira = novaTransacao(ana, carteira, "Cinema", lazer, true);
        long automatica = novaTransacao(ana, banco, "Pix", null, false);
        long manual = novaTransacao(ana, carteira, "Pix", null, true);

        encontra(List.of(automatica, noBanco), "contaId", banco);
        encontra(List.of(manual, naCarteira), "contaId", carteira);
        encontra(List.of(noBanco), "categoriaId", mercado);
        encontra(List.of(manual, automatica), "semCategoria", true);
        encontra(List.of(manual, automatica, naCarteira, noBanco), "semCategoria", false);
        encontra(List.of(naCarteira), "categoriaId", lazer, "semCategoria", false);
    }

    @Test
    void deveBuscarTextoLiteralSemDiferenciarAcentosNemMaiusculas() throws Exception {
        long acucar = novaTransacao(ana, banco, "Pão de Açúcar", null, false);
        long porcento = novaTransacao(ana, banco, "Desconto 10%", null, false);
        long sublinhado = novaTransacao(ana, banco, "Codigo a_b", null, false);
        long parecido = novaTransacao(ana, banco, "Codigo axb 100", null, false);

        encontra(List.of(acucar), "texto", "pao de  ACUCAR");
        encontra(List.of(acucar), "texto", " Açúc ");
        encontra(List.of(porcento), "texto", "%");
        encontra(List.of(porcento), "texto", "10%");
        encontra(List.of(sublinhado), "texto", "a_b");
        encontra(List.of(sublinhado), "texto", "_");
        encontra(List.of(), "texto", "\\");
        encontra(List.of(parecido, sublinhado, porcento, acucar), "texto", "  ");
    }

    @Test
    void deveBuscarNaDescricaoAtualENaoNaOriginal() throws Exception {
        long id = novaTransacao(ana, banco, "PIX 123", null, false);
        jdbc.update("update transacoes set descricao = 'Feira', descricao_normalizada = 'FEIRA' where id = ?", id);

        encontra(List.of(id), "texto", "feira");
        encontra(List.of(), "texto", "pix");
    }

    /** Cada transação errada falha em um só dos filtros, então ignorar qualquer um deles muda o resultado. */
    @Test
    void deveCombinarTodosOsFiltros() throws Exception {
        long certa = novaTransacao(ana, banco, DIA, "Feira", -10, mercado, false);
        novaTransacao(ana, banco, DIA.minusDays(1), "Feira", -10, mercado, false);
        novaTransacao(ana, banco, DIA.plusDays(1), "Feira", -10, mercado, false);
        novaTransacao(ana, carteira, DIA, "Feira", -10, mercado, false);
        novaTransacao(ana, banco, DIA, "Feira", -10, lazer, false);
        novaTransacao(ana, banco, DIA, "Cinema", -10, mercado, false);
        long semCategoria = novaTransacao(ana, banco, DIA, "Feira", -10, null, false);

        encontra(List.of(certa), "de", DIA, "ate", DIA, "contaId", banco, "categoriaId", mercado, "texto", "feira");
        encontra(List.of(semCategoria),
                "de", DIA, "ate", DIA, "contaId", banco, "semCategoria", true, "texto", "feira");
    }

    /**
     * O índice já entrega as linhas em ordem de id e esconderia a falta do desempate na consulta. Por isso a
     * paginação é conferida também sem índices: o pedido roda nesta thread e entra na mesma transação.
     */
    @ParameterizedTest(name = "usando índice: {0}")
    @ValueSource(booleans = {true, false})
    void devePaginarSemRepetirNemPularQuandoAsDatasSaoIguais(boolean usandoIndice) throws Exception {
        long maisAntiga = novaTransacao(ana, banco, DIA.minusDays(1), "Antiga", -10, null, false);
        List<Long> esperados = new ArrayList<>(LongStream.range(0, 6)
                .map(i -> novaTransacao(ana, banco, "Igual", null, false)).boxed().toList().reversed());
        // Mais nova no id e mais velha na data: a data vem primeiro na ordem.
        long antigaComIdMaior = novaTransacao(ana, banco, DIA.minusDays(1), "Antiga", -10, null, false);
        esperados.addAll(List.of(antigaComIdMaior, maisAntiga));

        TransactionStatus transacao = gerenciador.getTransaction(null);
        try {
            for (String acesso : List.of("indexscan", "indexonlyscan", "bitmapscan")) {
                jdbc.execute("set local enable_" + acesso + " = " + usandoIndice);
            }
            conferirPaginas(esperados);
        } finally {
            gerenciador.rollback(transacao);
        }
    }

    private void conferirPaginas(List<Long> esperados) throws Exception {
        List<Long> vistos = new ArrayList<>();
        for (int pagina = 0; pagina < 3; pagina++) {
            MockHttpServletResponse resposta = listar("pagina", pagina, "tamanho", 3)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.itens", hasSize(pagina < 2 ? 3 : 2)))
                    .andExpect(jsonPath("$.pagina").value(pagina))
                    .andExpect(jsonPath("$.tamanho").value(3))
                    .andExpect(jsonPath("$.totalItens").value(8))
                    .andExpect(jsonPath("$.totalPaginas").value(3))
                    .andReturn().getResponse();
            vistos.addAll(ids(resposta));
        }

        assertThat(vistos).isEqualTo(esperados);
        listar("pagina", 3, "tamanho", 3).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens", hasSize(0)))
                .andExpect(jsonPath("$.totalItens").value(8))
                .andExpect(jsonPath("$.totalPaginas").value(3));
    }

    @Test
    void deveContarNosTotaisSoOQueOFiltroEncontra() throws Exception {
        for (int i = 0; i < 3; i++) {
            novaTransacao(ana, banco, "Feira", mercado, false);
            novaTransacao(ana, banco, "Cinema", lazer, false);
        }

        listar("categoriaId", mercado, "tamanho", 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.itens", hasSize(2)))
                .andExpect(jsonPath("$.totalItens").value(3))
                .andExpect(jsonPath("$.totalPaginas").value(2));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({
            "de,           10/03/2031,           Valor inválido.",
            "de,           2031-02-30,           Valor inválido.",
            "ate,          2026-02-30,           Valor inválido.",
            "ate,          ontem,                Valor inválido.",
            "de,           1899-12-31,           A data precisa ficar entre 1900 e 2999.",
            "ate,          3000-01-01,           A data precisa ficar entre 1900 e 2999.",
            "contaId,      abc,                  Valor inválido.",
            "categoriaId,  99999999999999999999, Valor inválido.",
            "semCategoria, talvez,               Valor inválido.",
            "pagina,       -1,                   A página começa em 0.",
            "pagina,       1000001,              A página pode ser no máximo 1000000.",
            "pagina,       abc,                  Valor inválido.",
            "tamanho,      0,                    O tamanho precisa ficar entre 1 e 100.",
            "tamanho,      101,                  O tamanho precisa ficar entre 1 e 100.",
            "tamanho,      1.5,                  Valor inválido."})
    void deveRecusarParametroInvalido(String parametro, String valor, String mensagem) throws Exception {
        recusado(listar(parametro, valor), parametro, mensagem);
    }

    @Test
    void deveRecusarTextoInvalidoEFiltrosContraditorios() throws Exception {
        recusado(listar("texto", "a".repeat(256)), "texto", "O texto pode ter no máximo 255 caracteres.");
        recusado(listar("texto", "a\u0000b"), "texto", "O texto contém caracteres inválidos.");
        recusado(listar("de", "2031-03-11", "ate", "2031-03-10"), "de",
                "A data inicial não pode ser depois da final.");
        recusado(listar("semCategoria", true, "categoriaId", mercado), "semCategoria",
                "Use categoriaId ou semCategoria, não os dois.");
    }

    /** O texto buscado tem as pontas limpas como as descrições; só com invisíveis, é o mesmo que não filtrar. */
    @ParameterizedTest
    @ValueSource(strings = {"\u200B", "\u00A0\u200BFeira\uFEFF"})
    void deveIgnorarInvisiveisNasPontasDoTexto(String texto) throws Exception {
        long id = novaTransacao(ana, banco, "Feira", mercado, false);

        encontra(List.of(id), "texto", texto);
    }

    @Test
    void deveAceitarOsLimitesDaPaginacao() throws Exception {
        listar("pagina", 1_000_000, "tamanho", 100, "texto", "a".repeat(255)).andExpect(status().isOk());
        listar("tamanho", 1).andExpect(status().isOk());
    }

    /** Uma consulta para a página e outra para o total, não importa quantas contas e categorias apareçam. */
    @Test
    void deveBuscarAPaginaComNumeroFixoDeConsultas() throws Exception {
        for (int i = 0; i < 6; i++) {
            novaTransacao(ana, novaConta(ana, "Conta " + i), "Feira", novaCategoria(ana, "Categoria " + i), false);
        }
        Statistics estatisticas = fabrica.unwrap(SessionFactory.class).getStatistics();
        estatisticas.setStatisticsEnabled(true);
        try {
            for (int tamanho : new int[] {1, 5}) {
                estatisticas.clear();
                listar("tamanho", tamanho).andExpect(status().isOk())
                        .andExpect(jsonPath("$.itens", hasSize(tamanho)))
                        .andExpect(jsonPath("$.itens[0].conta.nome").value("Conta 5"))
                        .andExpect(jsonPath("$.itens[0].categoria.nome").value("Categoria 5"));
                assertThat(estatisticas.getPrepareStatementCount()).as("consultas com %d itens", tamanho).isEqualTo(2);
            }
        } finally {
            estatisticas.setStatisticsEnabled(false);
        }
    }

    private long noDia(int dia) {
        return novaTransacao(ana, banco, DIA.withDayOfMonth(dia), "Feira", -10, null, false);
    }

    private ResultActions listar(Object... nomesEValores) throws Exception {
        MockHttpServletRequestBuilder pedido = requisicao(GET, TRANSACOES, tokenAna);
        campos(nomesEValores).forEach((nome, valor) -> pedido.param(nome, valor.toString()));
        return mvc.perform(pedido);
    }

    private void encontra(List<Long> esperados, Object... filtros) throws Exception {
        MockHttpServletResponse resposta = listar(filtros)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItens").value(esperados.size()))
                .andReturn().getResponse();
        assertThat(ids(resposta)).as("filtros %s", List.of(filtros)).isEqualTo(esperados);
    }

    private static List<Long> ids(MockHttpServletResponse resposta) throws Exception {
        return JsonPath.<List<Number>>read(corpo(resposta), "$.itens[*].id").stream().map(Number::longValue).toList();
    }

    private static void recusado(ResultActions resposta, String campo, String mensagem) throws Exception {
        resposta.andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.erros[*].campo", contains(campo)))
                .andExpect(jsonPath("$.erros[0].mensagem").value(mensagem));
    }
}
