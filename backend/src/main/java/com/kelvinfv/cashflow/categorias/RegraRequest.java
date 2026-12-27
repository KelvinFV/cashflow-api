package com.kelvinfv.cashflow.categorias;

import com.kelvinfv.cashflow.comum.Preenchido;
import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegraRequest(
        @Preenchido(message = "Informe o texto que a descrição deve conter.")
        @Size(max = 200, message = "O texto pode ter no máximo 200 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "O texto contém caracteres inválidos.")
        String texto,

        @NotNull(message = "Informe a categoria.")
        Long categoriaId,

        @NotNull(message = "Informe a prioridade.")
        @Min(value = 0, message = "A prioridade precisa ficar entre 0 e 9999.")
        @Max(value = 9999, message = "A prioridade precisa ficar entre 0 e 9999.")
        Integer prioridade) {

    public RegraRequest {
        texto = Textos.aparar(texto);
    }
}
