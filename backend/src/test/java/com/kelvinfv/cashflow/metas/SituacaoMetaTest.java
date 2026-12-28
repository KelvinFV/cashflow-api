package com.kelvinfv.cashflow.metas;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SituacaoMetaTest {

    @ParameterizedTest
    @CsvSource({
            "0, 2031-03-11, EM_ANDAMENTO",
            "99, 2031-03-10, EM_ANDAMENTO",
            "99, 2031-03-09, ATRASADA",
            "100, 2031-03-09, CONCLUIDA",
            "101, 2031-03-11, CONCLUIDA"})
    void deveClassificarPeloGuardadoEDepoisPeloPrazo(long guardado, LocalDate prazo, SituacaoMeta situacao) {
        assertThat(SituacaoMeta.de(guardado, 100, prazo, LocalDate.of(2031, 3, 10))).isEqualTo(situacao);
    }
}
