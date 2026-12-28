package com.kelvinfv.cashflow.metas;

import com.kelvinfv.cashflow.comum.Percentual;
import java.time.LocalDate;

public record MetaResponse(
        Long id,
        String nome,
        long valorAlvoCentavos,
        long valorGuardadoCentavos,
        LocalDate prazo,
        long percentual,
        SituacaoMeta situacao) {

    static MetaResponse de(Meta meta, LocalDate hoje) {
        long guardado = meta.getValorGuardadoCentavos();
        long alvo = meta.getValorAlvoCentavos();
        return new MetaResponse(meta.getId(), meta.getNome(), alvo, guardado, meta.getPrazo(),
                Percentual.paraBaixo(guardado, alvo), SituacaoMeta.de(guardado, alvo, meta.getPrazo(), hoje));
    }
}
