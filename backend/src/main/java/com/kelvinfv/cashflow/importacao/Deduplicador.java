package com.kelvinfv.cashflow.importacao;

import java.util.HashMap;
import java.util.Map;

/**
 * Compara quantidades, porque duas compras iguais no mesmo dia são possíveis. Se o banco já tem N transações com a
 * mesma impressão digital, as N primeiras do arquivo são repetidas e as outras são novas.
 */
final class Deduplicador {

    private final Map<ImpressaoDigital, Long> restantes;

    Deduplicador(Map<ImpressaoDigital, Long> gravadas) {
        this.restantes = new HashMap<>(gravadas);
    }

    /** Deve ser chamado uma vez por linha, na ordem do arquivo: cada chamada consome uma das já gravadas. */
    boolean duplicada(ImpressaoDigital impressao) {
        long quantas = restantes.getOrDefault(impressao, 0L);
        if (quantas == 0) {
            return false;
        }
        restantes.put(impressao, quantas - 1);
        return true;
    }
}
