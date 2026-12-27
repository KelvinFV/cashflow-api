package com.kelvinfv.cashflow.categorias;

public record RegraResponse(Long id, String texto, int prioridade, CategoriaResponse categoria) {

    static RegraResponse de(Regra regra) {
        return new RegraResponse(regra.getId(), regra.getTexto(), regra.getPrioridade(),
                CategoriaResponse.de(regra.getCategoria()));
    }
}
