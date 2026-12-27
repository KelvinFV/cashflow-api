package com.kelvinfv.cashflow.transacoes;

import com.kelvinfv.cashflow.comum.Preenchido;
import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record NovaTransacaoRequest(
        @NotNull(message = "Informe a conta.")
        Long contaId,

        @NotNull(message = "Informe a data.")
        LocalDate data,

        @Preenchido(message = "Informe a descrição.")
        @Size(max = 255, message = "A descrição pode ter no máximo 255 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "A descrição contém caracteres inválidos.")
        String descricao,

        @NotNull(message = "Informe o valor em centavos.")
        @Min(value = -Transacao.MAXIMO_CENTAVOS, message = "O valor não pode passar de R$ 10 bilhões.")
        @Max(value = Transacao.MAXIMO_CENTAVOS, message = "O valor não pode passar de R$ 10 bilhões.")
        Long valorCentavos,

        Long categoriaId) {

    public NovaTransacaoRequest {
        descricao = Textos.aparar(descricao);
    }
}
