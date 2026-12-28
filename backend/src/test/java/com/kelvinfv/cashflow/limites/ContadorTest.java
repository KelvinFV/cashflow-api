package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** Duas tentativas a cada 10 minutos. O tamanho máximo do mapa está em LimitesDeAcessoTest. */
class ContadorTest {

    private static final Instant INICIO = Instant.parse("2031-03-10T12:00:00Z");
    private static final Instant FIM = INICIO.plus(Duration.ofMinutes(10));

    private final Contador contador = new Contador(new Limite(2, Duration.ofMinutes(10)));

    /** Quem só pergunta, como quem insiste bloqueado, não ocupa memória. */
    @Test
    void naoDeveGuardarChaveSoDeConsultar() {
        for (int i = 0; i < 1_000; i++) {
            assertThat(contador.espera("chave" + i, INICIO)).isZero();
        }
        assertThat(contador.chaves()).isZero();
    }

    /** A janela conta da primeira tentativa: as seguintes não a empurram para a frente. */
    @Test
    void deveVencerContandoDaPrimeiraTentativa() {
        contador.somar("ana", INICIO);
        contador.somar("ana", FIM.minusSeconds(1));

        assertThat(contador.espera("ana", FIM.minusSeconds(1))).isEqualTo(Duration.ofSeconds(1));
        assertThat(contador.espera("ana", FIM.minusNanos(1))).isEqualTo(Duration.ofNanos(1));
        assertThat(contador.espera("ana", FIM)).isZero();
        assertThat(contador.chaves()).isZero();
    }

    /** Vence só o que é antigo, mesmo com chaves de idades diferentes no mapa. */
    @Test
    void deveEsquecerSoAsJanelasVencidas() {
        contador.somar("antiga", INICIO);
        Instant depois = INICIO.plusSeconds(300);
        contador.somar("nova", depois);
        contador.somar("nova", depois);

        assertThat(contador.espera("antiga", FIM)).isZero();
        assertThat(contador.chaves()).isEqualTo(1);
        assertThat(contador.espera("nova", FIM)).isEqualTo(Duration.ofSeconds(300));
    }

    /** O pedido termina depois que a janela dele venceu: o desconto não pode dar crédito à janela nova. */
    @Test
    void naoDeveDescontarDeOutraJanela() {
        Contador.Janela vencida = contador.somar("ana", INICIO);
        contador.espera("ana", FIM);
        contador.somar("ana", FIM);
        contador.somar("ana", FIM);

        vencida.descontar();

        assertThat(contador.espera("ana", FIM)).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void deveRecusarLimiteSemSentido() {
        for (int maximo : new int[] {0, -1}) {
            assertThatIllegalArgumentException().isThrownBy(() -> new Limite(maximo, Duration.ofMinutes(1)));
        }
        for (Duration janela : new Duration[] {null, Duration.ZERO, Duration.ofMillis(999), Duration.ofDays(-1)}) {
            assertThatIllegalArgumentException().isThrownBy(() -> new Limite(1, janela));
        }
    }
}
