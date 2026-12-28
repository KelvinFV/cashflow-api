package com.kelvinfv.cashflow.importacao;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record PreviaRequest(
        @NotNull(message = "Informe a conta.")
        Long contaId,

        @NotNull(message = "Informe o layout do arquivo.")
        @Valid
        Layout layout) {
}
