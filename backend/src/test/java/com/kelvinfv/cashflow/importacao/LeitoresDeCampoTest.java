package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LeitoresDeCampoTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "12,50|1250", "12,5|1250", "12|1200", "0,07|7", "1.234,56|123456", "1234,56|123456",
        "1.234.567,89|123456789", "1.234|123400", "-12,50|-1250", "+12,50|1250", "- 12,50|-1250",
        "R$ 12,50|1250", "-R$ 12,50|-1250", "R$ -12,50|-1250", "R$12,50|1250",
        "R$\u00A01.234,56|123456", "-\u00A0R$\u00A012,50|-1250", "\u221212,50|-1250", "R$ \u221212,50|-1250",
        "0,00|0", "10.000.000.000,00|1000000000000", "90071992547409,93|9007199254740993"
    })
    void deveLerValorComVirgulaDecimal(String texto, long centavos) {
        assertThat(LeitorDeValor.ler(texto, SeparadorDecimal.VIRGULA)).hasValue(centavos);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"12.50|1250", "1,234.56|123456", "-1,199.90|-119990", "1,234|123400", "7|700"})
    void deveLerValorComPontoDecimal(String texto, long centavos) {
        assertThat(LeitorDeValor.ler(texto, SeparadorDecimal.PONTO)).hasValue(centavos);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "12,505", "12,500", "12.50", "1.23,45", "12.345.6,00", "1234.567,00", ",50", "12,",
        "--5", "-R$ -5", "+-5", "1 234,00", "12 34", "1e3", "5-", "US$ 5", "\u0661\u0662", "99999999999999999999999999999999"})
    void deveRecusarValorForaDoFormato(String texto) {
        assertThat(LeitorDeValor.ler(texto, SeparadorDecimal.VIRGULA)).isEmpty();
    }

    @Test
    void naoDeveConfundirMilharComDecimal() {
        assertThat(LeitorDeValor.ler("1.234", SeparadorDecimal.PONTO)).isEmpty();
        assertThat(LeitorDeValor.ler("12,50", SeparadorDecimal.PONTO)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"01/12/2026, 2026-12-01", "2026-12-01, 2026-12-01", "29/02/2028, 2028-02-29",
        "01/12/2026 10:30, 2026-12-01", "01/12/2026 23:59:59, 2026-12-01", "2026-12-01 9:05, 2026-12-01",
        "2026-12-01T00:00:00, 2026-12-01"})
    void deveLerDataNosDoisFormatos(String texto, LocalDate data) {
        assertThat(LeitorDeData.ler(texto)).contains(data);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "31/02/2026", "29/02/2027", "2026-02-30", "12/31/2026", "1/12/2026", "01/12/26", "01-12-2026",
        "2026/12/01", "20261201", "01/12/26 10:30", "01/12/2026 24:00", "01/12/2026 10:60", "01/12/2026 10",
        "01/12/2026 10:30:61", "01/12/2026 10:30 x", "31/02/2026 10:30", "2026-12-01T23:30:00Z", "00/01/2026", "+2026-12-1"})
    void deveRecusarDataForaDoFormatoOuInexistente(String texto) {
        assertThat(LeitorDeData.ler(texto)).isEmpty();
    }
}
