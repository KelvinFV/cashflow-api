package com.kelvinfv.cashflow.categorias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class ReaplicacaoTest extends TesteComTransacoes {

    @Autowired
    private RegraService regras;

    @Autowired
    private RegraRepository repositorio;

    @Autowired
    private PlatformTransactionManager gerenciador;

    @Autowired
    private HikariDataSource pool;

    private long conta;
    private long mercado;
    private long transporte;

    @BeforeEach
    void criarContaECategorias() {
        conta = novaConta(ana, "Banco");
        mercado = novaCategoria(ana, "Mercado");
        transporte = novaCategoria(ana, "Transporte");
    }

    /** Descrição e a regra que deve vencer. Os nomes das categorias repetem o texto de cada regra. */
    static Stream<Arguments> descricoes() {
        return Stream.of(
                Arguments.of("Padaria do Bairro", "padaria"),
                Arguments.of("PADARIA", "padaria"),
                Arguments.of("compra na pàdárìa", "padaria"),
                Arguments.of("Compra no Pão de Açúcar 12", "PÃO DE AÇÚCAR"),
                Arguments.of("PAO DE ACUCAR", "PÃO DE AÇÚCAR"),
                Arguments.of("Pa\u0303o   de\u00A0Ac\u0327u\u0301car", "PÃO DE AÇÚCAR"),
                Arguments.of("Uber Eats", "uber eats"),
                Arguments.of("Uber Viagem", "uber"),
                Arguments.of("Empate um e dois", "empate"),
                Arguments.of("dois um EMPATE", "empate"),
                Arguments.of("Desconto de 10%", "10%"),
                Arguments.of("Desconto de 100", null),
                Arguments.of("Codigo a_b", "a_b"),
                Arguments.of("Codigo axb", null),
                Arguments.of("Pasta c\\d", "c\\d"),
                Arguments.of("Pasta cd", null),
                Arguments.of("Hauptstrasse 5", "straße"),
                Arguments.of("HAUPTSTRAßE 5", "straße"),
                Arguments.of("Pizza \uD83C\uDF55 grande", "\uD83C\uDF55"),
                Arguments.of("Pizza \uD83C\uDF54 grande", null),
                Arguments.of("Pada ria", null),
                Arguments.of("Sem nada parecido", null));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("descricoes")
    void deveEscolherAMesmaCategoriaNoLancamentoENaReaplicacao(String descricao, String esperada) throws Exception {
        // "uber" tem prioridade menor que "uber eats"; "um" e "dois" perdem o empate por terem id maior.
        String[] textos = {"uber", "uber eats", "padaria", "PÃO DE AÇÚCAR", "empate", "um e", "dois", "10%", "a_b",
                "c\\d", "straße", "\uD83C\uDF55"};
        for (String texto : textos) {
            novaRegra(ana, texto, novaCategoria(ana, "regra " + texto), "uber".equals(texto) ? 9 : 5);
        }
        long gravada = novaTransacao(ana, conta, descricao, null, false);
        String categoriaEsperada = esperada == null ? null : "regra " + esperada;

        String noLancamento = regras.aplicador(ana.getId()).categoriaPara(descricao)
                .map(Categoria::getNome).orElse(null);
        reaplicar(tokenAna, 1, esperada == null ? 0 : 1);

        assertThat(noLancamento).isEqualTo(categoriaEsperada);
        assertThat(nomeDaCategoria(gravada)).isEqualTo(categoriaEsperada);
    }

    @Test
    void deveContarAnalisadasEAlteradasENaoMudarNadaNaSegundaVez() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long nova = novaTransacao(ana, conta, "Feira de domingo", null, false);
        long trocada = novaTransacao(ana, conta, "Feira de sábado", transporte, false);
        long certa = novaTransacao(ana, conta, "Feira", mercado, false);
        long semRegra = novaTransacao(ana, conta, "Ônibus", transporte, false);
        long semRegraNemCategoria = novaTransacao(ana, conta, "Pix", null, false);
        novaTransacao(ana, conta, "Feira manual", transporte, true);

        reaplicar(tokenAna, 5, 2);
        reaplicar(tokenAna, 5, 0);

        for (long id : new long[] {nova, trocada, certa}) {
            conferir(id, mercado, false);
        }
        conferir(semRegra, transporte, false);
        conferir(semRegraNemCategoria, null, false);
    }

    @Test
    void naoDeveTocarNasManuaisInclusiveSemCategoria() throws Exception {
        novaRegra(ana, "feira", mercado, 1);
        long comCategoria = novaTransacao(ana, conta, "Feira", transporte, true);
        long semCategoria = novaTransacao(ana, conta, "Feira", null, true);

        reaplicar(tokenAna, 0, 0);

        conferir(comCategoria, transporte, true);
        conferir(semCategoria, null, true);
    }

    @Test
    void deveMexerSoNasTransacoesDoUsuarioLogado() throws Exception {
        long mercadoDaBia = novaCategoria(bia, "Mercado");
        novaRegra(ana, "feira", mercado, 1);
        novaRegra(bia, "feira", mercadoDaBia, 1);
        long daAna = novaTransacao(ana, conta, "Feira", null, false);
        long daBia = novaTransacao(bia, novaConta(bia, "Banco"), "Feira", null, false);

        reaplicar(tokenAna, 1, 1);
        conferir(daAna, mercado, false);
        conferir(daBia, null, false);

        reaplicar(tokenBia, 1, 1);
        conferir(daAna, mercado, false);
        conferir(daBia, mercadoDaBia, false);
    }

    @Test
    void deveCasarNaDescricaoOriginalOuNaAtual() throws Exception {
        long id = novaTransacao(ana, conta, "PIX 123", null, false);
        mvc.perform(requisicao(PUT, TRANSACOES + "/" + id, tokenAna, campos("descricao", "Feira do Zé")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoriaManual").value(false));

        novaRegra(ana, "feira", mercado, 5);
        reaplicar(tokenAna, 1, 1);
        conferir(id, mercado, false);

        // A prioridade vale entre as duas descrições: a regra da original vence por ter número menor.
        novaRegra(ana, "pix", transporte, 1);
        reaplicar(tokenAna, 1, 1);
        conferir(id, transporte, false);
    }

    @Test
    void deveUsarARegraJaAlterada() throws Exception {
        long regra = novaRegra(ana, "feira", mercado, 1);
        long id = novaTransacao(ana, conta, "Feira", mercado, false);
        mvc.perform(requisicao(PUT, REGRAS + "/" + regra, tokenAna,
                campos("texto", "FÉIRA", "categoriaId", transporte, "prioridade", 1))).andExpect(status().isOk());

        reaplicar(tokenAna, 1, 1);

        conferir(id, transporte, false);
    }

    @Test
    void deveLimitarOTempoSoDentroDaTransacao() throws Exception {
        TransactionTemplate transacao = new TransactionTemplate(gerenciador);

        transacao.executeWithoutResult(status -> {
            regras.reaplicar(ana.getId());
            assertThat(milissegundos("statement_timeout")).isBetween(5_000, 10_000);
            assertThat(milissegundos("lock_timeout")).isEqualTo(5_000);
        });
        reaplicar(tokenAna, 0, 0);

        // Todas as conexões do pool ao mesmo tempo, para incluir as que acabaram de ser usadas.
        List<Connection> conexoes = new ArrayList<>();
        try {
            for (int i = 0; i < pool.getMaximumPoolSize(); i++) {
                conexoes.add(pool.getConnection());
            }
            for (Connection conexao : conexoes) {
                JdbcTemplate direto = new JdbcTemplate(new SingleConnectionDataSource(conexao, true));
                assertThat(direto.queryForObject("show statement_timeout", String.class)).isEqualTo("0");
                // O limite do application-test.yml, em toda conexão: nem o da reaplicação nem o das migrations sobrou.
                assertThat(direto.queryForObject("show lock_timeout", String.class)).isEqualTo("5s");
            }
        } finally {
            for (Connection conexao : conexoes) {
                conexao.close();
            }
        }
    }

    /** O limite é da transação inteira: o que os comandos anteriores gastaram é descontado do próximo. */
    @Test
    void deveCancelarOComandoQuePassaDoTempoQueResta() {
        TransactionTemplate transacao = new TransactionTemplate(gerenciador);

        assertThatThrownBy(() -> transacao.executeWithoutResult(status -> {
            jdbc.execute("select pg_sleep(0.3)");
            assertThat(repositorio.limitarTempo(1_000)).matches("[1-7]?\\d?\\dms");
            assertThat(repositorio.limitarTempo(200)).isEqualTo("1ms");
            jdbc.execute("select pg_sleep(5)");
        })).isInstanceOf(QueryTimeoutException.class);
    }

    private int milissegundos(String configuracao) {
        return jdbc.queryForObject("select setting::int from pg_settings where name = ?", Integer.class, configuracao);
    }

    private void reaplicar(String token, int analisadas, int alteradas) throws Exception {
        mvc.perform(requisicao(POST, REGRAS + "/reaplicar", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analisadas").value(analisadas))
                .andExpect(jsonPath("$.alteradas").value(alteradas));
    }

    private void conferir(long transacao, Long categoria, boolean manual) {
        assertThat(linha("transacoes", transacao)).containsEntry("categoria_id", categoria)
                .containsEntry("categoria_manual", manual);
    }

    private String nomeDaCategoria(long transacao) {
        return jdbc.queryForObject("select c.nome from transacoes t left join categorias c on c.id = t.categoria_id "
                + "where t.id = ?", String.class, transacao);
    }
}
