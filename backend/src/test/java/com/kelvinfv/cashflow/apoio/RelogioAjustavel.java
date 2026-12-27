package com.kelvinfv.cashflow.apoio;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Relógio parado em um instante fixo, que só anda quando o teste manda. */
public class RelogioAjustavel extends Clock {

    /** Tem nanossegundos de propósito, para conferir o truncamento feito pela aplicação. */
    public static final Instant INICIO = Instant.parse("2031-03-10T12:00:00.123456789Z");

    private volatile Instant agora = INICIO;

    public void reiniciar() {
        agora = INICIO;
    }

    public void avancar(Duration duracao) {
        agora = agora.plus(duracao);
    }

    @Override
    public Instant instant() {
        return agora;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return Clock.fixed(agora, zona);
    }
}
