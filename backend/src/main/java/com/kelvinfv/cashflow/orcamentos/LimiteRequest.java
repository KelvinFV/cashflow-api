package com.kelvinfv.cashflow.orcamentos;

import com.kelvinfv.cashflow.transacoes.Transacao;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Na edição só o limite muda: para outro mês ou outra categoria, cria-se outro orçamento. */
public record LimiteRequest(
        @NotNull(message = "Informe o limite em centavos.")
        @Min(value = 1, message = "O limite precisa ser maior que zero.")
        @Max(value = Transacao.MAXIMO_CENTAVOS, message = "O limite não pode passar de R$ 10 bilhões.")
        Long limiteCentavos) {
}
