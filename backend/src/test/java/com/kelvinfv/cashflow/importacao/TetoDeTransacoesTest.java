package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.auth.Usuario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** 50.000 transações por usuário, somando todas as contas. */
class TetoDeTransacoesTest extends TesteComTransacoes {

    private static final String DETALHE = "O máximo é de 50.000 transações por usuário";

    private long conta;
    private long outra;

    @BeforeEach
    void criarContas() {
        conta = novaConta(ana, "Banco");
        outra = novaConta(ana, "Outra");
    }

    @Test
    void deveValerNaImportacaoENoLancamentoManual() throws Exception {
        encher(ana, outra, 49_998);
        encher(bia, novaConta(bia, "Banco"), 10);
        byte[] tres = extrato("10/03/2031;A;1,00", "10/03/2031;B;1,00", "10/03/2031;C;1,00");
        byte[] duas = extrato("10/03/2031;A;1,00", "10/03/2031;B;1,00");

        recusou(importar(tres));
        assertThat(contar("transacoes")).isEqualTo(50_008);
        assertThat(importar(duas).getStatus()).isEqualTo(201);

        recusou(lancar(conta, tokenAna));
        recusou(importar(tres));
        // Nada novo para gravar: reimportar continua possível no teto.
        assertThat(corpo(importar(duas))).contains("\"gravadas\":0,\"duplicadas\":2");
        assertThat(contar("transacoes")).isEqualTo(50_010);

        jdbc.update("delete from transacoes where descricao = 'A'");
        assertThat(lancar(conta, tokenAna).getStatus()).isEqualTo(201);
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
