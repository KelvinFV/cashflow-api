package com.kelvinfv.cashflow.transacoes;

import com.kelvinfv.cashflow.categorias.CategoriaResponse;
import java.time.LocalDate;

public record TransacaoResponse(Long id, LocalDate data, String descricao, long valorCentavos, ContaResumo conta,
        CategoriaResponse categoria, boolean categoriaManual) {

    public record ContaResumo(Long id, String nome) {
    }

    static TransacaoResponse de(Transacao transacao) {
        return new TransacaoResponse(transacao.getId(), transacao.getData(), transacao.getDescricao(),
                transacao.getValorCentavos(),
                new ContaResumo(transacao.getConta().getId(), transacao.getConta().getNome()),
                transacao.getCategoria() == null ? null : CategoriaResponse.de(transacao.getCategoria()),
                transacao.isCategoriaManual());
    }
}
