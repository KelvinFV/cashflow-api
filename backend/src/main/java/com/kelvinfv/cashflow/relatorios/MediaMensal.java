package com.kelvinfv.cashflow.relatorios;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Contas da comparação com os meses anteriores. Devolvem null quando não há com o que comparar. */
final class MediaMensal {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private MediaMensal() {
    }

    /** Arredondada ao centavo, com a metade para cima. */
    static Long calcular(long totalCentavos, int meses) {
        if (meses == 0) {
            return null;
        }
        return BigDecimal.valueOf(totalCentavos)
                .divide(BigDecimal.valueOf(meses), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    /** Quantos por cento o valor está acima (positivo) ou abaixo (negativo) da média, no inteiro mais próximo. */
    static Long variacaoPercentual(long valorCentavos, Long mediaCentavos) {
        if (mediaCentavos == null || mediaCentavos == 0) {
            return null;
        }
        return BigDecimal.valueOf(valorCentavos - mediaCentavos).multiply(CEM)
                .divide(BigDecimal.valueOf(mediaCentavos), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }
}
