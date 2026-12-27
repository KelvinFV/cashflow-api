package com.kelvinfv.cashflow.comum;

import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;

/** Identifica qual restrição do banco foi violada, para não tratar todo erro de integridade como duplicidade. */
public final class Violacoes {

    private Violacoes() {
    }

    /**
     * Lê o nome no campo próprio do erro do PostgreSQL. O getConstraintName() do Hibernate interpreta o texto
     * da mensagem em inglês e devolve null quando o servidor responde em português.
     */
    public static boolean da(DataIntegrityViolationException erro, String restricao) {
        return erro.getMostSpecificCause() instanceof PSQLException causa
                && causa.getServerErrorMessage() != null
                && restricao.equals(causa.getServerErrorMessage().getConstraint());
    }
}
