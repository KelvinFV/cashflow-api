package com.kelvinfv.cashflow.orcamentos;

public enum SituacaoOrcamento {
    OK, ATENCAO, ESTOURADO;

    /** Compara os valores, e não o percentual arredondado: gasto >= 80% do limite é 5 x gasto >= 4 x limite. */
    static SituacaoOrcamento de(long gastoCentavos, long limiteCentavos) {
        if (gastoCentavos >= limiteCentavos) {
            return ESTOURADO;
        }
        return gastoCentavos * 5 >= limiteCentavos * 4 ? ATENCAO : OK;
    }
}
