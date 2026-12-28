package com.kelvinfv.cashflow.limites;

import java.time.Duration;

/** Quantas tentativas cabem em cada janela de tempo. */
public record Limite(int maximo, Duration janela) {

    public Limite {
        if (maximo < 1 || janela == null || janela.toSeconds() < 1) {
            throw new IllegalArgumentException(
                    "Cada limite de cashflow.limites precisa de maximo e janela (em segundos) de pelo menos 1.");
        }
    }
}
