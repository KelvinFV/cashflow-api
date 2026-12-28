package com.kelvinfv.cashflow.comum;

/** Contas de porcentagem só com inteiros. */
public final class Percentual {

    private Percentual() {
    }

    /**
     * Quantos por cento a parte é do total, arredondado para baixo. O maior gasto possível em um mês
     * (50.000 transações de R$ 10 bilhões) vezes 100 ainda cabe em um long.
     */
    public static long paraBaixo(long parte, long total) {
        return Math.multiplyExact(parte, 100L) / total;
    }
}
