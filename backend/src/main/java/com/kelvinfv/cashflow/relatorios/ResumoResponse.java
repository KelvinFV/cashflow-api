package com.kelvinfv.cashflow.relatorios;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;

/** A média e a variação são nulas quando não há meses anteriores com que comparar. */
public record ResumoResponse(
        @Schema(type = "string", example = "2026-12") YearMonth mes,
        long receitasCentavos,
        long despesasCentavos,
        long saldoCentavos,
        Long mediaDespesasCentavos,
        int mesesNaMedia,
        Long variacaoPercentual) {
}
