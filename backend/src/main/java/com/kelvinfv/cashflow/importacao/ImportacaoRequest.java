package com.kelvinfv.cashflow.importacao;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Objects;

/**
 * "ignorar" traz os números das linhas que não devem ser gravadas. Os nulos são descartados aqui, e não recusados com
 * @NotNull em cada elemento: juntar milhares de erros de validação custava um tempo quadrático.
 */
public record ImportacaoRequest(
        @NotNull(message = "Informe a conta.")
        Long contaId,

        @NotNull(message = "Informe o layout do arquivo.")
        @Valid
        Layout layout,

        @Size(max = LeitorDeExtrato.MAXIMO_LINHAS, message = "São aceitas no máximo 5000 linhas para ignorar.")
        List<Long> ignorar) {

    public ImportacaoRequest {
        ignorar = ignorar == null ? List.of() : ignorar.stream().filter(Objects::nonNull).toList();
    }
}
