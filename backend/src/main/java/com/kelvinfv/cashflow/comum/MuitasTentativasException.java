package com.kelvinfv.cashflow.comum;

import java.time.Duration;

/** Passou de um limite de tentativas. Vira 429, com o tempo de espera no Retry-After. */
public class MuitasTentativasException extends RuntimeException {

    private final long segundos;

    public MuitasTentativasException(Duration espera) {
        super("Muitas tentativas em pouco tempo. Aguarde um pouco e tente de novo.");
        // Para cima, para quem esperar exatamente o que foi pedido não ser recusado de novo.
        this.segundos = Math.max(1, espera.plusSeconds(1).minusNanos(1).toSeconds());
    }

    public long getSegundos() {
        return segundos;
    }
}
