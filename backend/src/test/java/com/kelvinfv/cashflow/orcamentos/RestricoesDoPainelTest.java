package com.kelvinfv.cashflow.orcamentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.time.LocalDate;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;

/** O que o próprio PostgreSQL recusa nas tabelas da V4, mesmo que um service esqueça de conferir. */
class RestricoesDoPainelTest extends TesteDoPainel {

    private static final LocalDate MARCO = LocalDate.of(2031, 3, 1);
    private static final long MAXIMO = 1_000_000_000_000L;

    @ParameterizedTest
    @ValueSource(strings = {"2031-03-02", "2031-03-31", "1899-12-01", "3000-01-01", "infinity", "-infinity"})
    void deveRecusarMesForaDaFaixaOuQueNaoSejaODiaPrimeiro(String mes) {
        viola("ck_orcamentos_mes", () -> jdbc.update("insert into orcamentos (usuario_id, categoria_id, mes, "
                + "limite_centavos, criado_em) values (?, ?, cast(? as date), 1, now())", ana.getId(), mercado, mes));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1900-01-01", "2999-12-01"})
    void deveAceitarOsMesesDosExtremos(LocalDate mes) {
        assertThat(linha("orcamentos", novoOrcamento(ana, mercado, mes, 1))).containsEntry("limite_centavos", 1L);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, MAXIMO + 1, Long.MAX_VALUE, Long.MIN_VALUE})
    void deveRecusarLimiteForaDaFaixa(long limite) {
        viola("ck_orcamentos_limite", () -> novoOrcamento(ana, mercado, MARCO, limite));
        long id = novoOrcamento(ana, mercado, MARCO, MAXIMO);
        viola("ck_orcamentos_limite",
                () -> jdbc.update("update orcamentos set limite_centavos = ? where id = ?", limite, id));
    }

    @Test
    void deveRecusarSoAMesmaCategoriaNoMesmoMes() {
        novoOrcamento(ana, mercado, MARCO, 1);
        novoOrcamento(ana, lazer, MARCO, 1);
        long deAbril = novoOrcamento(ana, mercado, MARCO.plusMonths(1), 1);

        viola("uk_orcamentos_usuario_mes_categoria", () -> novoOrcamento(ana, mercado, MARCO, 2));
        viola("uk_orcamentos_usuario_mes_categoria",
                () -> jdbc.update("update orcamentos set mes = ? where id = ?", MARCO, deAbril));
    }

    @Test
    void deveRecusarCategoriaDeOutroUsuarioOuInexistente() {
        long daBia = novaCategoria(bia, "Mercado");
        long daAna = novoOrcamento(ana, mercado, MARCO, 1);

        viola("fk_orcamentos_categoria", () -> novoOrcamento(ana, daBia, MARCO, 1));
        viola("fk_orcamentos_categoria", () -> novoOrcamento(bia, mercado, MARCO, 1));
        viola("fk_orcamentos_categoria", () -> novoOrcamento(ana, ID_INEXISTENTE, MARCO, 1));
        viola("fk_orcamentos_categoria",
                () -> jdbc.update("update orcamentos set categoria_id = ? where id = ?", daBia, daAna));
        viola("fk_orcamentos_categoria",
                () -> jdbc.update("update orcamentos set usuario_id = ? where id = ?", bia.getId(), daAna));
    }

    @Test
    void deveApagarSoOsOrcamentosDaCategoriaApagada() {
        novoOrcamento(ana, mercado, MARCO, 1);
        novoOrcamento(ana, mercado, MARCO.plusMonths(1), 1);
        long doLazer = novoOrcamento(ana, lazer, MARCO, 1);
        long daBia = novoOrcamento(bia, novaCategoria(bia, "Mercado"), MARCO, 1);

        jdbc.update("delete from categorias where id = ?", mercado);

        assertThat(jdbc.queryForList("select id from orcamentos", Long.class))
                .containsExactlyInAnyOrder(doLazer, daBia);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0, 2031-03-10, ck_metas_valor_alvo",
            "-1, 0, 2031-03-10, ck_metas_valor_alvo",
            "1000000000001, 0, 2031-03-10, ck_metas_valor_alvo",
            "1, -1, 2031-03-10, ck_metas_valor_guardado",
            "1, 1000000000001, 2031-03-10, ck_metas_valor_guardado",
            "1, 0, 1899-12-31, ck_metas_prazo",
            "1, 0, 3000-01-01, ck_metas_prazo"})
    void deveRecusarMetaForaDaFaixa(long alvo, long guardado, LocalDate prazo, String restricao) {
        viola(restricao, () -> novaMeta(ana, "Viagem", alvo, guardado, prazo));
        long id = novaMeta(ana, "Viagem", 1, 0, DIA);
        viola(restricao, () -> jdbc.update("update metas set valor_alvo_centavos = ?, valor_guardado_centavos = ?, "
                + "prazo = ? where id = ?", alvo, guardado, prazo, id));
    }

    @ParameterizedTest
    @CsvSource({"1, 0, 1900-01-01", "1000000000000, 1000000000000, 2999-12-31"})
    void deveAceitarMetaNosExtremos(long alvo, long guardado, LocalDate prazo) {
        assertThat(linha("metas", novaMeta(ana, "a".repeat(60), alvo, guardado, prazo)))
                .containsEntry("valor_alvo_centavos", alvo).containsEntry("valor_guardado_centavos", guardado);
    }

    @Test
    void deveRecusarMetaSemDonoOuComNomeLongo() {
        viola("fk_metas_usuario", () -> jdbc.update("insert into metas (usuario_id, nome, valor_alvo_centavos, "
                + "valor_guardado_centavos, prazo, criado_em) values (?, 'a', 1, 0, ?, now())", ID_INEXISTENTE, DIA));
        assertThat(catchThrowableOfType(DataIntegrityViolationException.class,
                () -> novaMeta(ana, "a".repeat(61), 1, 0, DIA))).isNotNull();
        assertThat(contar("metas")).isZero();
    }

    @ParameterizedTest
    @CsvSource({"orcamentos, usuario_id", "orcamentos, categoria_id", "orcamentos, mes",
            "orcamentos, limite_centavos", "orcamentos, criado_em", "metas, usuario_id", "metas, nome",
            "metas, valor_alvo_centavos", "metas, valor_guardado_centavos", "metas, prazo", "metas, criado_em"})
    void deveRecusarColunaNula(String tabela, String coluna) {
        novoOrcamento(ana, mercado, MARCO, 1);
        novaMeta(ana, "Viagem", 1, 0, DIA);

        assertThat(catchThrowableOfType(DataIntegrityViolationException.class,
                () -> jdbc.update("update " + tabela + " set " + coluna + " = null")))
                .hasMessageContaining("\"" + coluna + "\"");
    }

    private static void viola(String restricao, ThrowingCallable acao) {
        DataIntegrityViolationException erro = catchThrowableOfType(DataIntegrityViolationException.class, acao);
        assertThat(erro).as(restricao).isNotNull();
        assertThat(Violacoes.da(erro, restricao)).as("%s em %s", restricao, erro.getMessage()).isTrue();
    }
}
