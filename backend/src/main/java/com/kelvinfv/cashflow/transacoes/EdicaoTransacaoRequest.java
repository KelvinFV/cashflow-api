package com.kelvinfv.cashflow.transacoes;

import com.kelvinfv.cashflow.comum.Preenchido;
import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Substitui os dois campos: categoriaId nulo ou ausente significa "Sem categoria". */
public record EdicaoTransacaoRequest(
        @Preenchido(message = "Informe a descrição.")
        @Size(max = 255, message = "A descrição pode ter no máximo 255 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "A descrição contém caracteres inválidos.")
        String descricao,

        Long categoriaId) {

    public EdicaoTransacaoRequest {
        descricao = Textos.aparar(descricao);
    }
}
