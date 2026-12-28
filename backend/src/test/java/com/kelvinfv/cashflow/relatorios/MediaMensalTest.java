package com.kelvinfv.cashflow.relatorios;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MediaMensalTest {

    @ParameterizedTest
    @CsvSource({
            "0, 0, ",
            "0, 3, 0",
            "100, 1, 100",
            "101, 2, 51",
            "100, 3, 33",
            "101, 3, 34",
            "150000000000000001, 3, 50000000000000000"})
    void deveCalcularAMediaComMetadeParaCima(long total, int meses, Long media) {
        assertThat(MediaMensal.calcular(total, meses)).isEqualTo(media);
    }

    @ParameterizedTest
    @CsvSource({
            "100, , ",
            "100, 0, ",
            "0, 0, ",
            "100, 100, 0",
            "0, 100, -100",
            "150, 100, 50",
            "1004, 1000, 0",
            "1005, 1000, 1",
            "996, 1000, 0",
            "995, 1000, -1",
            "50000000000000000, 1, 4999999999999999900"})
    void deveCalcularAVariacaoNoInteiroMaisProximo(long valor, Long media, Long variacao) {
        assertThat(MediaMensal.variacaoPercentual(valor, media)).isEqualTo(variacao);
    }
}
