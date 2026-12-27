package com.kelvinfv.cashflow.comum;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/** Identifica qual restrição do banco foi violada, para não tratar todo erro de integridade como duplicidade. */
public final class Violacoes {

    private Violacoes() {
    }

    public static boolean da(DataIntegrityViolationException erro, String restricao) {
        return erro.getCause() instanceof ConstraintViolationException violacao
                && restricao.equalsIgnoreCase(violacao.getConstraintName());
    }
}
