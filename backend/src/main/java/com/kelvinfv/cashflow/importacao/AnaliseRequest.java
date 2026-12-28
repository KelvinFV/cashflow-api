package com.kelvinfv.cashflow.importacao;

/** O que a pessoa fixou para refazer a análise. Um campo nulo deixa a análise descobrir. */
public record AnaliseRequest(Separador separador, Boolean temCabecalho) {

    static final AnaliseRequest NADA_FIXADO = new AnaliseRequest(null, null);
}
