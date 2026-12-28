package com.kelvinfv.cashflow.relatorios;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;
import java.util.List;

public record EvolucaoResponse(List<Mes> meses) {

    @Schema(name = "MesDaEvolucao")
    public record Mes(
            @Schema(type = "string", example = "2026-12") YearMonth mes,
            long receitasCentavos,
            long despesasCentavos,
            long saldoCentavos) {
    }
}
