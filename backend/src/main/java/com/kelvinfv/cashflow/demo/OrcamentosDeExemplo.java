package com.kelvinfv.cashflow.demo;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;

/**
 * Os limites saem do que já foi gasto, e não o contrário: assim as três situações aparecem em qualquer dia do mês,
 * inclusive no primeiro, em que quase nada foi gasto ainda.
 */
final class OrcamentosDeExemplo {

    /** R$ 5,00. Um limite de verdade é um número redondo. */
    private static final long PASSO = 500;

    private OrcamentosDeExemplo() {
    }

    static List<DadosDeExemplo.Orcamento> para(List<DadosDeExemplo.Transacao> transacoes, List<YearMonth> meses) {
        return meses.stream().flatMap(mes -> doMes(transacoes, mes)).toList();
    }

    private static Stream<DadosDeExemplo.Orcamento> doMes(List<DadosDeExemplo.Transacao> transacoes, YearMonth mes) {
        long alimentacao = gasto(transacoes, mes, "Alimentação");
        long mercado = gasto(transacoes, mes, "Mercado");
        return Stream.of(
                // Estourado: o limite é uns 90% do gasto.
                orcamento(mes, "Alimentação", alimentacao * 9 / 10 / PASSO * PASSO),
                // Atenção: o gasto fica perto de 88% do limite, dentro da faixa de 80% a 100%.
                orcamento(mes, "Mercado", (mercado * 100 / 88 / PASSO + 1) * PASSO),
                folgado(transacoes, mes, "Transporte", 70_000),
                folgado(transacoes, mes, "Lazer", 45_000),
                folgado(transacoes, mes, "Moradia", 320_000));
    }

    /** Dentro do limite: o costumeiro, ou o dobro do gasto se ele tiver sido alto. */
    private static DadosDeExemplo.Orcamento folgado(List<DadosDeExemplo.Transacao> transacoes, YearMonth mes,
            String categoria, long costumeiro) {
        long gasto = gasto(transacoes, mes, categoria);
        return orcamento(mes, categoria, gasto * 5 < costumeiro * 4 ? costumeiro : gasto * 2 / PASSO * PASSO);
    }

    private static DadosDeExemplo.Orcamento orcamento(YearMonth mes, String categoria, long limite) {
        return new DadosDeExemplo.Orcamento(mes.atDay(1), categoria, limite);
    }

    private static long gasto(List<DadosDeExemplo.Transacao> transacoes, YearMonth mes, String categoria) {
        LocalDate inicio = mes.atDay(1);
        LocalDate fim = mes.plusMonths(1).atDay(1);
        return -transacoes.stream()
                .filter(t -> categoria.equals(t.categoria()) && t.valorCentavos() < 0)
                .filter(t -> !t.data().isBefore(inicio) && t.data().isBefore(fim))
                .mapToLong(DadosDeExemplo.Transacao::valorCentavos).sum();
    }
}
