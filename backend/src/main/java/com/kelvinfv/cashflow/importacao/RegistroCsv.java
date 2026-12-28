package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.List;

/**
 * Um registro do CSV, que pode ocupar mais de uma linha física. "numero" é a linha em que ele começa.
 * Quando as aspas estão erradas, "erro" diz o motivo e não há campos.
 */
record RegistroCsv(int numero, List<String> campos, String erro) {

    boolean valido() {
        return erro == null;
    }

    /** O campo, ou vazio se a linha tiver menos colunas. */
    String campo(int coluna) {
        return coluna < campos.size() ? campos.get(coluna) : "";
    }

    /** Quantas colunas há até a última que não está vazia. */
    int colunasPreenchidas() {
        int quantidade = campos.size();
        while (quantidade > 0 && Textos.aparar(campos.get(quantidade - 1)).isEmpty()) {
            quantidade--;
        }
        return quantidade;
    }
}
