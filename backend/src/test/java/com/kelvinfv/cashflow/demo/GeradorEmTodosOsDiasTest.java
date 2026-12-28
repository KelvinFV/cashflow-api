package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.categorias.CategoriaService;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** O visitante pode entrar em qualquer dia, e ninguém escolhe a semente: por isso muitas combinações, e não exemplos. */
class GeradorEmTodosOsDiasTest {

    private enum Situacao { OK, ATENCAO, ESTOURADO }

    /** Um ano e meio de dias seguidos, com o 29 de fevereiro de 2032 no meio. */
    @Test
    void deveGerarDadosCoerentesEmTodosOsDias() {
        LocalDate fim = LocalDate.of(2032, 7, 1);
        for (LocalDate hoje = LocalDate.of(2031, 1, 1); hoje.isBefore(fim); hoje = hoje.plusDays(1)) {
            conferir(hoje, hoje.toEpochDay() * 31);
        }
    }

    /** O dia 1 tem menos gastos, então é onde uma semente azarada estragaria os orçamentos. */
    @Test
    void deveGerarDadosCoerentesComMuitasSementes() {
        for (LocalDate hoje : List.of(LocalDate.of(2031, 3, 1), LocalDate.of(2032, 2, 29),
                LocalDate.of(2031, 12, 31))) {
            for (long semente = -100; semente < 100; semente++) {
                conferir(hoje, semente);
            }
            conferir(hoje, Long.MIN_VALUE);
            conferir(hoje, Long.MAX_VALUE);
        }
    }

    /** Sem assertThat por linha: são centenas de milhares de linhas. */
    private static void conferir(LocalDate hoje, long semente) {
        DadosDeExemplo dados = GeradorDeExemplo.gerar(hoje, semente);
        String caso = hoje + " com a semente " + semente;
        YearMonth atual = YearMonth.from(hoje);
        LocalDate primeiroDia = atual.minusMonths(11).atDay(1);
        Set<String> contas = dados.contas().stream().map(DadosDeExemplo.Conta::nome).collect(Collectors.toSet());
        Map<YearMonth, Map<String, Long>> gastos = new HashMap<>();
        Map<YearMonth, Long> receitas = new HashMap<>();

        LocalDate anterior = primeiroDia;
        for (DadosDeExemplo.Transacao transacao : dados.transacoes()) {
            boolean valida = !transacao.data().isBefore(anterior) && !transacao.data().isAfter(hoje)
                    && transacao.valorCentavos() != 0 && Math.abs(transacao.valorCentavos()) <= 1_000_000
                    && contas.contains(transacao.conta()) && !transacao.descricao().isBlank()
                    && transacao.descricao().length() <= 255
                    && (transacao.categoria() == null || CategoriaService.PADRAO.contains(transacao.categoria()));
            if (!valida) {
                throw new AssertionError(caso + ": " + transacao);
            }
            anterior = transacao.data();
            YearMonth mes = YearMonth.from(transacao.data());
            if (transacao.valorCentavos() > 0) {
                receitas.merge(mes, transacao.valorCentavos(), Long::sum);
            } else if (transacao.categoria() != null) {
                gastos.computeIfAbsent(mes, m -> new HashMap<>())
                        .merge(transacao.categoria(), -transacao.valorCentavos(), Long::sum);
            }
        }

        assertThat(receitas).as(caso).hasSize(12);
        assertThat(gastos).as(caso).hasSize(12);
        // O visitante precisa conseguir importar os três extratos de exemplo (83 linhas): o teto dele é de 650.
        assertThat(dados.transacoes().size()).as(caso).isLessThanOrEqualTo(560);
        Set<List<Object>> chaves = new HashSet<>();
        for (YearMonth mes : List.of(atual.minusMonths(1), atual)) {
            EnumSet<Situacao> situacoes = EnumSet.noneOf(Situacao.class);
            for (DadosDeExemplo.Orcamento orcamento : dados.orcamentos()) {
                if (orcamento.mes().equals(mes.atDay(1))) {
                    long limite = orcamento.limiteCentavos();
                    long gasto = gastos.get(mes).getOrDefault(orcamento.categoria(), 0L);
                    assertThat(limite).as(caso).isPositive();
                    assertThat(chaves.add(List.of(mes, orcamento.categoria()))).as("repetido: " + caso).isTrue();
                    situacoes.add(gasto >= limite ? Situacao.ESTOURADO
                            : gasto * 100 >= limite * 80 ? Situacao.ATENCAO : Situacao.OK);
                }
            }
            assertThat(situacoes).as("%s, mês %s", caso, mes).isEqualTo(EnumSet.allOf(Situacao.class));
        }
        assertThat(dados.orcamentos()).as(caso).hasSize(chaves.size());
        for (DadosDeExemplo.Meta meta : dados.metas()) {
            assertThat(meta.alvoCentavos()).as(caso).isPositive();
            assertThat(meta.guardadoCentavos()).as(caso).isBetween(1L, meta.alvoCentavos());
            assertThat(meta.prazo()).as(caso).isAfter(hoje);
        }
    }
}
