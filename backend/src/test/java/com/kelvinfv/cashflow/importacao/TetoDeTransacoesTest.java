package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.auth.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** 10.000 transações por usuário, somando todas as contas. */
class TetoDeTransacoesTest extends TesteComTransacoes {

    private static final String DETALHE = "O máximo é de 10.000 transações por usuário";

    private long conta;
    private long outra;

    @BeforeEach
    void criarContas() {
        conta = novaConta(ana, "Banco");
        outra = novaConta(ana, "Outra");
    }

    @Test
    void deveValerNaImportacaoENoLancamentoManual() throws Exception {
        encher(ana, outra, 9_998);
        encher(bia, novaConta(bia, "Banco"), 10);
        byte[] tres = extrato("10/03/2031;A;1,00", "10/03/2031;B;1,00", "10/03/2031;C;1,00");
        byte[] duas = extrato("10/03/2031;A;1,00", "10/03/2031;B;1,00");

        recusou(importar(tres));
        assertThat(contar("transacoes")).isEqualTo(10_008);
        assertThat(importar(duas).getStatus()).isEqualTo(201);

        recusou(lancar(conta, tokenAna));
        recusou(importar(tres));
        // Nada novo para gravar: reimportar continua possível no teto.
        assertThat(corpo(importar(duas))).contains("\"gravadas\":0,\"duplicadas\":2");
        assertThat(contar("transacoes")).isEqualTo(10_010);

        jdbc.update("delete from transacoes where descricao = 'A'");
        assertThat(lancar(conta, tokenAna).getStatus()).isEqualTo(201);
    }

    /** Quem já tinha mais quando o teto diminuiu não perde nada: só não inclui. */
    @Test
    void deveManterOsDadosDeQuemJaPassouDoTeto() throws Exception {
        encher(ana, outra, 10_500);
        long id = jdbc.queryForObject("select min(id) from transacoes", Long.class);

        recusou(lancar(conta, tokenAna));
        assertThat(executar(requisicao(PUT, TRANSACOES + "/" + id, tokenAna, campos("descricao", "Editada")))
                .getStatus()).isEqualTo(200);
        assertThat(executar(requisicao(DELETE, TRANSACOES + "/" + id, tokenAna)).getStatus()).isEqualTo(204);
        assertThat(contar("transacoes")).isEqualTo(10_499);
    }

    private void encher(Usuario dono, long conta, int quantidade) {
        jdbc.update("insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, "
                + "descricao_original, descricao_original_normalizada, valor_centavos, categoria_manual, criado_em) "
                + "select ?, ?, date '2026-12-01', 'x', 'X', 'x', 'X', n, false, now() from generate_series(1, ?) n",
                dono.getId(), conta, quantidade);
    }

    private MockHttpServletResponse importar(byte[] arquivo) throws Exception {
        return enviarArquivo(IMPORTACOES, arquivo, campos("contaId", conta, "layout", layout()), tokenAna);
    }

    private MockHttpServletResponse lancar(long conta, String token) throws Exception {
        return executar(requisicao(POST, TRANSACOES, token, campos("contaId", conta, "data", "2031-03-10",
                "descricao", "Pix", "valorCentavos", 1)));
    }

    private static void recusou(MockHttpServletResponse resposta) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(409);
        assertThat(corpo(resposta)).contains(DETALHE);
    }
}
