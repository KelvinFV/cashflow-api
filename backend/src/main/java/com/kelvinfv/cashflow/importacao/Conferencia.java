package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.categorias.AplicadorDeRegras;
import java.util.List;
import org.springframework.stereotype.Component;

/** Decide a situação e a categoria de cada linha. A prévia e a confirmação usam a mesma conferência. */
@Component
public class Conferencia {

    private final ImportacaoRepository importacoes;

    public Conferencia(ImportacaoRepository importacoes) {
        this.importacoes = importacoes;
    }

    List<LinhaConferida> conferir(List<LinhaLida> linhas, Long contaId, Long usuarioId, AplicadorDeRegras regras) {
        List<ImpressaoDigital> impressoes =
                linhas.stream().filter(LinhaLida::valida).map(ImpressaoDigital::de).toList();
        Deduplicador deduplicador = new Deduplicador(importacoes.contarGravadas(contaId, usuarioId, impressoes));
        return linhas.stream().map(linha -> conferir(linha, deduplicador, regras)).toList();
    }

    private static LinhaConferida conferir(LinhaLida linha, Deduplicador deduplicador, AplicadorDeRegras regras) {
        if (!linha.valida()) {
            return new LinhaConferida(linha, Situacao.ERRO, null);
        }
        if (deduplicador.duplicada(ImpressaoDigital.de(linha))) {
            return new LinhaConferida(linha, Situacao.DUPLICADA, null);
        }
        return new LinhaConferida(linha, Situacao.NOVA, regras.categoriaPara(linha.descricao()).orElse(null));
    }
}
