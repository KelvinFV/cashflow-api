package com.kelvinfv.cashflow.relatorios;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;
import java.util.List;

public record EstabelecimentosResponse(
        @Schema(type = "string", example = "2026-12") YearMonth mes,
        List<EstabelecimentoResponse> estabelecimentos) {
}
