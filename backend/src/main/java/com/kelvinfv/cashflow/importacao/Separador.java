package com.kelvinfv.cashflow.importacao;

public enum Separador {
    PONTO_E_VIRGULA(';'),
    VIRGULA(',');

    private final char caractere;

    Separador(char caractere) {
        this.caractere = caractere;
    }

    char caractere() {
        return caractere;
    }
}
