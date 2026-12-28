package com.kelvinfv.cashflow.relatorios;

import com.kelvinfv.cashflow.categorias.CategoriaResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;
import java.util.List;

public record GastosResponse(
        @Schema(type = "string", example = "2026-12") YearMonth mes,
        long totalCentavos,
        List<Item> categorias) {

    /** Categoria nula é o gasto sem categoria. */
    @Schema(name = "GastoDaCategoriaNoMes")
    public record Item(CategoriaResponse categoria, long totalCentavos, Long mediaCentavos) {
    }
}
