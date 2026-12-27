package com.kelvinfv.cashflow.transacoes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.comum.Violacoes;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

/** O que o próprio PostgreSQL recusa, mesmo que um service esqueça de conferir. */
class RestricoesDoBancoTest extends TesteComTransacoes {

    private long contaDaAna;
    private long contaDaBia;
    private long categoriaDaAna;
    private long categoriaDaBia;

    @BeforeEach
    void criarContasECategorias() {
        contaDaAna = novaConta(ana, "Banco");
        contaDaBia = novaConta(bia, "Banco");
        categoriaDaAna = novaCategoria(ana, "Mercado");
        categoriaDaBia = novaCategoria(bia, "Mercado");
    }

    @Test
    void deveRecusarLigacaoEntreDadosDeUsuariosDiferentes() {
        long daAna = novaTransacao(ana, contaDaAna, "Feira", categoriaDaAna, false);
        long regraDaAna = novaRegra(ana, "feira", categoriaDaAna, 1);

        viola("fk_transacoes_conta", () -> novaTransacao(ana, contaDaBia, "Feira", null, false));
        viola("fk_transacoes_categoria", () -> novaTransacao(ana, contaDaAna, "Feira", categoriaDaBia, true));
        viola("fk_regras_categoria", () -> novaRegra(ana, "feira", categoriaDaBia, 1));
        viola("fk_transacoes_conta",
                () -> jdbc.update("update transacoes set conta_id = ? where id = ?", contaDaBia, daAna));
        viola("fk_transacoes_categoria",
                () -> jdbc.update("update transacoes set categoria_id = ? where id = ?", categoriaDaBia, daAna));
        viola("fk_regras_categoria",
                () -> jdbc.update("update regras set categoria_id = ? where id = ?", categoriaDaBia, regraDaAna));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1_000_000_000_001L, -1_000_000_000_001L, Long.MAX_VALUE, Long.MIN_VALUE})
    void deveRecusarValorZeroOuAcimaDoLimite(long valor) {
        viola("ck_transacoes_valor", () -> novaTransacao(ana, contaDaAna, DIA, "Feira", valor, null, false));
    }

    @ParameterizedTest
    @ValueSource(longs = {1_000_000_000_000L, -1_000_000_000_000L, 1, -1})
    void deveAceitarValorAteOLimite(long valor) {
        assertThatCode(() -> novaTransacao(ana, contaDaAna, DIA, "Feira", valor, null, false))
                .doesNotThrowAnyException();
    }

    @Test
    void deveRecusarRegraComTextoNormalizadoVazio() {
        viola("ck_regras_texto", () -> novaRegra(ana, "\u0301", categoriaDaAna, 1));
    }

    private static void viola(String restricao, ThrowingCallable acao) {
        DataIntegrityViolationException erro = catchThrowableOfType(DataIntegrityViolationException.class, acao);
        assertThat(erro).as(restricao).isNotNull();
        assertThat(Violacoes.da(erro, restricao)).as("%s em %s", restricao, erro.getMessage()).isTrue();
    }
}
