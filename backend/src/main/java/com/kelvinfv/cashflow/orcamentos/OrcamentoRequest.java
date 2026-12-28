package com.kelvinfv.cashflow.orcamentos;

import com.kelvinfv.cashflow.comum.MesPermitido;
import com.kelvinfv.cashflow.transacoes.Transacao;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.YearMonth;

public record OrcamentoRequest(
        @Schema(type = "string", example = "2026-12")
        @NotNull(message = "Informe o mês, no formato aaaa-mm.")
        @MesPermitido
        YearMonth mes,

        @NotNull(message = "Informe a categoria.")
        Long categoriaId,

        @NotNull(message = "Informe o limite em centavos.")
        @Min(value = 1, message = "O limite precisa ser maior que zero.")
        @Max(value = Transacao.MAXIMO_CENTAVOS, message = "O limite não pode passar de R$ 10 bilhões.")
        Long limiteCentavos) {
}
