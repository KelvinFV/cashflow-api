package com.kelvinfv.cashflow.contas;

import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ContaRequest(
        @NotBlank(message = "Informe o nome da conta.")
        @Size(max = 60, message = "O nome da conta pode ter no máximo 60 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "O nome da conta contém caracteres inválidos.")
        String nome,

        @NotNull(message = "Informe o tipo da conta: CORRENTE, CARTAO ou CARTEIRA.")
        TipoConta tipo) {

    public ContaRequest {
        nome = Textos.aparar(nome);
    }
}
