package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.time.LocalDate;

/**
 * O que identifica uma transação dentro de uma conta. A conta não aparece porque cada importação usa uma só.
 * A descrição é a original, que não muda quando a pessoa edita a transação.
 */
record ImpressaoDigital(LocalDate data, long valorCentavos, String descricaoNormalizada) {

    static ImpressaoDigital de(LinhaLida linha) {
        return new ImpressaoDigital(linha.data(), linha.valorCentavos(), Textos.normalizar(linha.descricao()));
    }
}
