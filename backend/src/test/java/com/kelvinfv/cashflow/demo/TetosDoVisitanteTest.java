package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.auth.Usuario;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Os tetos dependem da marca do usuário, e não do perfil demo, então esta classe usa o contexto comum. Em cada caso a
 * Ana, que tem cadastro, passa do teto do visitante.
 */
class TetosDoVisitanteTest extends TesteComTransacoes {

    private static final LocalDate MARCO = LocalDate.of(2031, 3, 1);

    private Usuario visitante;
    private String token;
    private long conta;
    private long mercado;
    private long lazer;

    @BeforeEach
    void criarVisitante() {
        visitante = usuarios.saveAndFlush(Usuario.visitante(relogio.instant()));
        token = tokenDe(visitante);
        conta = novaConta(visitante, "Banco");
        mercado = novaCategoria(visitante, "Mercado");
        lazer = novaCategoria(visitante, "Lazer");
    }

    @Test
    void deveLimitarAsTransacoesTambemNaImportacao() throws Exception {
        encherTransacoes(visitante, conta, 648);
        long contaDaAna = novaConta(ana, "Banco");
        encherTransacoes(ana, contaDaAna, 650);
        byte[] tres = extrato("10/03/2031;A;1,00", "10/03/2031;B;1,00", "10/03/2031;C;1,00");
        byte[] duas = extrato("10/03/2031;A;1,00", "10/03/2031;B;1,00");

        recusou(importar(tres, conta, token), "O máximo é de 650 transações por usuário");
        assertThat(transacoesDe(visitante)).as("nenhuma linha do arquivo recusado").isEqualTo(648);
        assertThat(importar(duas, conta, token).getStatus()).isEqualTo(201);
        assertThat(transacoesDe(visitante)).isEqualTo(650);

        recusou(lancar(conta, token), "O máximo é de 650 transações por usuário");
        assertThat(corpo(importar(duas, conta, token))).contains("\"gravadas\":0,\"duplicadas\":2");
        jdbc.update("delete from transacoes where usuario_id = ? and descricao = 'A'", visitante.getId());
        assertThat(lancar(conta, token).getStatus()).isEqualTo(201);

        assertThat(importar(tres, contaDaAna, tokenAna).getStatus()).isEqualTo(201);
        assertThat(lancar(contaDaAna, tokenAna).getStatus()).isEqualTo(201);
    }

    @Test
    void deveLimitarOsOrcamentosTambemNaCopia() throws Exception {
        novoOrcamento(visitante, mercado, MARCO, 100);
        novoOrcamento(visitante, lazer, MARCO, 200);
        encherOrcamentos(visitante, mercado, 297);
        List<String> antes = fotografiaDoBanco();

        // São 299, e a cópia tem dois.
        recusou(copiar(token), "A cópia passaria do máximo de 300 orçamentos por usuário, e nada foi copiado.");
        assertThat(fotografiaDoBanco()).isEqualTo(antes);

        assertThat(orcar(lazer, "2031-06", token).getStatus()).isEqualTo(201);
        recusou(orcar(lazer, "2031-07", token), "Você já tem 300 orçamentos, o máximo permitido.");
        jdbc.update("delete from orcamentos where usuario_id = ? and mes < date '1920-01-01' and mes >= "
                + "date '1919-11-01'", visitante.getId());
        assertThat(corpo(copiar(token))).isEqualTo("{\"copiados\":2}");

        long daAna = novaCategoria(ana, "Mercado");
        encherOrcamentos(ana, daAna, 300);
        assertThat(orcar(daAna, "2031-03", tokenAna).getStatus()).isEqualTo(201);
        assertThat(corpo(copiar(tokenAna))).isEqualTo("{\"copiados\":1}");
    }

    @Test
    void deveLimitarOsPerfis() throws Exception {
        for (int i = 0; i < 4; i++) {
            novoPerfil(visitante, "Perfil " + i);
        }
        for (int i = 0; i < 5; i++) {
            novoPerfil(ana, "Perfil " + i);
        }

        MockHttpServletResponse ultimo = criar(PERFIS, perfil("Quinto", layout()), token);
        assertThat(ultimo.getStatus()).as(corpo(ultimo)).isEqualTo(201);
        recusou(criar(PERFIS, perfil("Mais um", layout()), token), "Você já tem 5 perfis, o máximo permitido.");
        assertThat(executar(requisicao(DELETE, PERFIS + "/" + idDe(ultimo), token)).getStatus()).isEqualTo(204);
        assertThat(criar(PERFIS, perfil("Mais um", layout()), token).getStatus()).isEqualTo(201);
        assertThat(criar(PERFIS, perfil("Sexto", layout()), tokenAna).getStatus()).isEqualTo(201);
    }

    @Test
    void deveLimitarAsContasInclusiveComPedidosSimultaneos() throws Exception {
        for (int i = 0; i < 20; i++) {
            novaConta(ana, "Conta " + i);
        }
        for (int i = 0; i < 17; i++) {
            novaConta(visitante, "Conta " + i);
        }
        AtomicInteger nome = new AtomicInteger();

        List<Integer> status = statusEmParalelo(6,
                () -> criar(CONTAS, conta("Nova " + nome.getAndIncrement()), token).getStatus());

        assertThat(status).containsExactly(201, 201, 409, 409, 409, 409);
        recusou(criar(CONTAS, conta("Mais uma"), token), "Você já tem 20 contas, o máximo permitido.");
        assertThat(criar(CONTAS, conta("Conta 21"), tokenAna).getStatus()).isEqualTo(201);
        assertThat(executar(requisicao(DELETE, CONTAS + "/" + conta, token)).getStatus()).isEqualTo(204);
        assertThat(criar(CONTAS, conta("Mais uma"), token).getStatus()).isEqualTo(201);
    }

    @Test
    void deveLimitarA50AsContasDeQuemTemCadastroComPedidosSimultaneos() throws Exception {
        for (int i = 0; i < 48; i++) {
            novaConta(ana, "Conta " + i);
        }
        AtomicInteger nome = new AtomicInteger();

        List<Integer> status = statusEmParalelo(6,
                () -> criar(CONTAS, conta("Nova " + nome.getAndIncrement()), tokenAna).getStatus());

        assertThat(status).containsExactly(201, 201, 409, 409, 409, 409);
        recusou(criar(CONTAS, conta("Mais uma"), tokenAna), "Você já tem 50 contas, o máximo permitido.");
    }

    private void encherTransacoes(Usuario dono, long conta, int quantidade) {
        jdbc.update("insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, "
                + "descricao_original, descricao_original_normalizada, valor_centavos, categoria_manual, criado_em) "
                + "select ?, ?, date '2031-02-01', 'x', 'X', 'x', 'X', n, false, now() from generate_series(1, ?) n",
                dono.getId(), conta, quantidade);
    }

    /** Um por mês, de 1900 em diante, longe dos meses usados nos testes. */
    private void encherOrcamentos(Usuario dono, long categoria, int quantidade) {
        jdbc.update("insert into orcamentos (usuario_id, categoria_id, mes, limite_centavos, criado_em) select ?, ?, "
                + "cast(date '1900-01-01' + make_interval(months => n) as date), 1, now() "
                + "from generate_series(1, ?) n", dono.getId(), categoria, quantidade);
    }

    private long transacoesDe(Usuario dono) {
        return jdbc.queryForObject("select count(*) from transacoes where usuario_id = ?", Long.class, dono.getId());
    }

    private MockHttpServletResponse importar(byte[] arquivo, long conta, String token) throws Exception {
        return enviarArquivo(IMPORTACOES, arquivo, campos("contaId", conta, "layout", layout()), token);
    }

    private MockHttpServletResponse lancar(long conta, String token) throws Exception {
        return criar(TRANSACOES, campos("contaId", conta, "data", "2031-03-10", "descricao", "Pix",
                "valorCentavos", 1), token);
    }

    private MockHttpServletResponse orcar(long categoria, String mes, String token) throws Exception {
        return criar(ORCAMENTOS, campos("mes", mes, "categoriaId", categoria, "limiteCentavos", 1), token);
    }

    /** De março para abril. */
    private MockHttpServletResponse copiar(String token) throws Exception {
        return criar(ORCAMENTOS + "/copiar", campos("mes", "2031-04"), token);
    }

    private static Map<String, Object> conta(String nome) {
        return campos("nome", nome, "tipo", "CORRENTE");
    }

    private MockHttpServletResponse criar(String rota, Map<String, Object> corpo, String token) throws Exception {
        return executar(requisicao(POST, rota, token, corpo));
    }

    private static void recusou(MockHttpServletResponse resposta, String detalhe) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(409);
        assertThat(resposta.getContentType()).startsWith("application/problem+json");
        assertThat(corpo(resposta)).contains(detalhe);
    }
}
