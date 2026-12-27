package com.kelvinfv.cashflow.categorias;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.List;
import java.util.Optional;

/**
 * Decide a categoria de uma transação que ainda não foi gravada. As regras são lidas do banco uma vez só
 * (RegraService.aplicador), então serve também para um lote. RegraRepository.reaplicar faz a mesma comparação
 * em SQL nas transações já gravadas: se uma mudar, a outra tem de mudar junto.
 */
public class AplicadorDeRegras {

    private final List<Regra> regras;

    /** Recebe as regras já em ordem de prioridade e id. */
    AplicadorDeRegras(List<Regra> regras) {
        this.regras = regras;
    }

    public Optional<Categoria> categoriaPara(String descricao) {
        String normalizada = Textos.normalizar(descricao);
        return regras.stream()
                .filter(regra -> normalizada.contains(regra.getTextoNormalizado()))
                .map(Regra::getCategoria)
                .findFirst();
    }
}
