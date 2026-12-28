package com.kelvinfv.cashflow.orcamentos;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.comum.Percentual;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SituacaoOrcamentoTest {

    @ParameterizedTest
    @CsvSource({
            "0, 10000, 0, OK",
            "7999, 10000, 79, OK",
            "8000, 10000, 80, ATENCAO",
            "9999, 10000, 99, ATENCAO",
            "10000, 10000, 100, ESTOURADO",
            "25099, 10000, 250, ESTOURADO",
            // 80% de 101 é 80,8: 80 centavos ainda não chegam lá.
            "80, 101, 79, OK",
            "81, 101, 80, ATENCAO",
            "0, 1, 0, OK",
            "1, 1, 100, ESTOURADO",
            // O maior gasto possível em um mês, com o menor limite.
            "50000000000000000, 1, 5000000000000000000, ESTOURADO",
            "799999999999, 1000000000000, 79, OK",
            "800000000000, 1000000000000, 80, ATENCAO"})
    void deveClassificarSemArredondar(long gasto, long limite, long percentual, SituacaoOrcamento situacao) {
        assertThat(SituacaoOrcamento.de(gasto, limite)).isEqualTo(situacao);
        assertThat(Percentual.paraBaixo(gasto, limite)).isEqualTo(percentual);
    }
}
