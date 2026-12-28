package com.kelvinfv.cashflow.metas;

import java.time.LocalDate;

public enum SituacaoMeta {
    EM_ANDAMENTO, ATRASADA, CONCLUIDA;

    /** No próprio dia do prazo a meta ainda não está atrasada. */
    static SituacaoMeta de(long guardadoCentavos, long alvoCentavos, LocalDate prazo, LocalDate hoje) {
        if (guardadoCentavos >= alvoCentavos) {
            return CONCLUIDA;
        }
        return prazo.isBefore(hoje) ? ATRASADA : EM_ANDAMENTO;
    }
}
