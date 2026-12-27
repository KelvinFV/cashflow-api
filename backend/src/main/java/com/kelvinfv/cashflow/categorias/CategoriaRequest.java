package com.kelvinfv.cashflow.categorias;

import com.kelvinfv.cashflow.comum.Preenchido;
import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CategoriaRequest(
        @Preenchido(message = "Informe o nome da categoria.")
        @Size(max = 60, message = "O nome da categoria pode ter no máximo 60 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "O nome da categoria contém caracteres inválidos.")
        String nome) {

    public CategoriaRequest {
        nome = Textos.aparar(nome);
    }
}
