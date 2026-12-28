package com.kelvinfv.cashflow.orcamentos;

import com.kelvinfv.cashflow.categorias.CategoriaResponse;
import com.kelvinfv.cashflow.comum.Percentual;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.YearMonth;

public record OrcamentoResponse(
        Long id,
        @Schema(type = "string", example = "2026-12") YearMonth mes,
        CategoriaResponse categoria,
        long limiteCentavos,
        long gastoCentavos,
        long percentual,
        SituacaoOrcamento situacao) {

    static OrcamentoResponse de(Orcamento orcamento, long gastoCentavos) {
        long limite = orcamento.getLimiteCentavos();
        return new OrcamentoResponse(orcamento.getId(), orcamento.getMes(),
                CategoriaResponse.de(orcamento.getCategoria()), limite, gastoCentavos,
                Percentual.paraBaixo(gastoCentavos, limite), SituacaoOrcamento.de(gastoCentavos, limite));
    }
}
