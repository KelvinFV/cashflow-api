package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DeduplicadorTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 1);

    @ParameterizedTest
    @CsvSource({"0, 2, 0", "1, 2, 1", "2, 2, 2", "3, 2, 2"})
    void deveMarcarComoDuplicadasSoAsPrimeiras(long gravadas, int noArquivo, int duplicadas) {
        Deduplicador deduplicador = new Deduplicador(Map.of(impressao("Café", 100), gravadas));

        assertThat(IntStream.range(0, noArquivo).mapToObj(i -> deduplicador.duplicada(impressao("Café", 100))))
                .containsExactlyElementsOf(
                        IntStream.range(0, noArquivo).mapToObj(i -> i < duplicadas).toList());
    }

    @Test
    void deveCompararDataValorEDescricaoNormalizada() {
        Deduplicador deduplicador = new Deduplicador(Map.of(impressao("Café  da Praça", 100), 9L));

        assertThat(deduplicador.duplicada(impressao("CAFE DA PRACA", 100))).isTrue();
        assertThat(deduplicador.duplicada(impressao("Café da Praça", -100))).isFalse();
        assertThat(deduplicador.duplicada(impressao("Café da Rua", 100))).isFalse();
        assertThat(deduplicador.duplicada(ImpressaoDigital.de(
                new LinhaLida(1, DIA.plusDays(1), "Café da Praça", 100L, null)))).isFalse();
    }

    private static ImpressaoDigital impressao(String descricao, long centavos) {
        return ImpressaoDigital.de(new LinhaLida(1, DIA, descricao, centavos, null));
    }
}
