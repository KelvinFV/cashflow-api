package com.kelvinfv.cashflow.orcamentos;

import com.kelvinfv.cashflow.comum.MesPermitido;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.YearMonth;

/** O mês que recebe a cópia. A origem é sempre o mês anterior a ele. */
public record CopiaRequest(
        @Schema(type = "string", example = "2026-12")
        @NotNull(message = "Informe o mês, no formato aaaa-mm.")
        @MesPermitido
        YearMonth mes) {
}
