package com.kelvinfv.cashflow.comum;

public final class Textos {

    /** Recusa caracteres de controle (o PostgreSQL não aceita NUL) e surrogates soltos. */
    public static final String SEM_CONTROLE = "[^\\p{Cc}\\p{Cs}]*";

    private Textos() {
    }

    public static String aparar(String texto) {
        return texto == null ? null : texto.strip();
    }
}
