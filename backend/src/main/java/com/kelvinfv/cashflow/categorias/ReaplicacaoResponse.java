package com.kelvinfv.cashflow.categorias;

/** Analisadas: transações sem categoria manual. Alteradas: as que mudaram de categoria. */
public record ReaplicacaoResponse(long analisadas, int alteradas) {
}
