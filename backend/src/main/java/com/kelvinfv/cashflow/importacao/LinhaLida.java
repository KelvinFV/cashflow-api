package com.kelvinfv.cashflow.importacao;

import java.time.LocalDate;

/** Uma linha do extrato já convertida. Com "motivo", é inválida e traz só o que deu para entender; com "aviso", é válida mas suspeita. */
record LinhaLida(int numero, LocalDate data, String descricao, Long valorCentavos, String motivo, String aviso) {

    LinhaLida(int numero, LocalDate data, String descricao, Long valorCentavos, String motivo) {
        this(numero, data, descricao, valorCentavos, motivo, null);
    }

    boolean valida() {
        return motivo == null;
    }
}
