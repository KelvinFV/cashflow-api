package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FaixaDeDatasTest {

    @ParameterizedTest
    @CsvSource({"1899-12-31, false", "1900-01-01, true", "2031-03-10, true", "2999-12-31, true", "3000-01-01, false"})
    void deveAceitarOsMesmosLimitesParaDatasEMeses(LocalDate data, boolean permitida) {
        assertThat(FaixaDeDatas.dataPermitida(data)).isEqualTo(permitida);
        assertThat(new MesPermitido.Validador().isValid(YearMonth.from(data), null)).isEqualTo(permitida);
    }
}
