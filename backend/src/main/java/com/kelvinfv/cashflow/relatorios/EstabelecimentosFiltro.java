package com.kelvinfv.cashflow.relatorios;

import com.kelvinfv.cashflow.comum.MesPermitido;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.YearMonth;

public record EstabelecimentosFiltro(
        @Schema(type = "string", example = "2026-12")
        @NotNull(message = "Informe o mês, no formato aaaa-mm.")
        @MesPermitido
        YearMonth mes,

        @Schema(defaultValue = "5")
        @Min(value = 1, message = "O limite precisa ficar entre 1 e 20.")
        @Max(value = 20, message = "O limite precisa ficar entre 1 e 20.")
        Integer limite) {

    public EstabelecimentosFiltro {
        limite = limite == null ? 5 : limite;
    }
}
