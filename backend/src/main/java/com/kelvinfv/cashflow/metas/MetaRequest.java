package com.kelvinfv.cashflow.metas;

import com.kelvinfv.cashflow.comum.Preenchido;
import com.kelvinfv.cashflow.comum.Textos;
import com.kelvinfv.cashflow.transacoes.Transacao;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record MetaRequest(
        @Preenchido(message = "Informe o nome da meta.")
        @Size(max = 60, message = "O nome da meta pode ter no máximo 60 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "O nome da meta contém caracteres inválidos.")
        String nome,

        @NotNull(message = "Informe o valor da meta em centavos.")
        @Min(value = 1, message = "O valor da meta precisa ser maior que zero.")
        @Max(value = Transacao.MAXIMO_CENTAVOS, message = "O valor da meta não pode passar de R$ 10 bilhões.")
        Long valorAlvoCentavos,

        @NotNull(message = "Informe o valor já guardado em centavos.")
        @Min(value = 0, message = "O valor guardado não pode ser negativo.")
        @Max(value = Transacao.MAXIMO_CENTAVOS, message = "O valor guardado não pode passar de R$ 10 bilhões.")
        Long valorGuardadoCentavos,

        @NotNull(message = "Informe o prazo.")
        LocalDate prazo) {

    public MetaRequest {
        nome = Textos.aparar(nome);
    }
}
