package com.kelvinfv.cashflow.comum;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.YearMonth;

/** O parâmetro ?mes=aaaa-mm. Em um record, o erro sai com o nome do campo, como nos corpos em JSON. */
public record MesFiltro(
        @Schema(type = "string", example = "2026-12")
        @NotNull(message = "Informe o mês, no formato aaaa-mm.")
        @MesPermitido
        YearMonth mes) {
}
