package com.kelvinfv.cashflow.relatorios;

import com.kelvinfv.cashflow.categorias.CategoriaResponse;
import com.kelvinfv.cashflow.comum.MesPermitido;
import com.kelvinfv.cashflow.relatorios.RelatorioRepository.GastoPorCategoria;
import com.kelvinfv.cashflow.relatorios.RelatorioRepository.Totais;
import java.time.YearMonth;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * As somas vêm prontas do banco. Aqui ficam só a escolha dos períodos, a média e a variação. O REPEATABLE READ faz as
 * consultas de um relatório verem os mesmos dados: sem ele, uma importação confirmada entre a contagem dos meses e a
 * soma distorceria a média. Como nada é gravado, ele não causa erro de serialização.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class RelatorioService {

    private static final int MESES_DA_MEDIA = 3;
    private static final int MAXIMO_MS_POR_CONSULTA = 5_000;
    private static final int MESES_DA_EVOLUCAO = 12;

    private final RelatorioRepository relatorios;

    public RelatorioService(RelatorioRepository relatorios) {
        this.relatorios = relatorios;
    }

    public ResumoResponse resumo(YearMonth mes, Long usuarioId) {
        relatorios.limitarTempo(MAXIMO_MS_POR_CONSULTA);
        int meses = relatorios.contarMesesDaMedia(mes, MESES_DA_MEDIA, usuarioId);
        Totais totais = relatorios.resumo(mes, mes.minusMonths(MESES_DA_MEDIA), usuarioId);
        Long media = MediaMensal.calcular(totais.despesasAnteriores(), meses);
        return new ResumoResponse(mes, totais.receitas(), totais.despesas(), totais.receitas() - totais.despesas(),
                media, meses, MediaMensal.variacaoPercentual(totais.despesas(), media));
    }

    public GastosResponse gastosPorCategoria(YearMonth mes, Long usuarioId) {
        relatorios.limitarTempo(MAXIMO_MS_POR_CONSULTA);
        int meses = relatorios.contarMesesDaMedia(mes, MESES_DA_MEDIA, usuarioId);
        List<GastoPorCategoria> gastos =
                relatorios.gastosPorCategoria(mes, mes.minusMonths(MESES_DA_MEDIA), usuarioId);
        return new GastosResponse(mes, gastos.stream().mapToLong(GastoPorCategoria::total).sum(),
                gastos.stream().map(gasto -> item(gasto, meses)).toList());
    }

    public EvolucaoResponse evolucao(YearMonth mes, Long usuarioId) {
        relatorios.limitarTempo(MAXIMO_MS_POR_CONSULTA);
        YearMonth primeiro = mes.minusMonths(MESES_DA_EVOLUCAO - 1);
        if (primeiro.isBefore(MesPermitido.MINIMO)) {
            primeiro = MesPermitido.MINIMO;
        }
        return new EvolucaoResponse(relatorios.evolucao(primeiro, mes, usuarioId).stream()
                .map(total -> new EvolucaoResponse.Mes(YearMonth.from(total.mes()), total.receitas(),
                        total.despesas(), total.receitas() - total.despesas()))
                .toList());
    }

    public EstabelecimentosResponse maioresEstabelecimentos(YearMonth mes, int limite, Long usuarioId) {
        relatorios.limitarTempo(MAXIMO_MS_POR_CONSULTA);
        return new EstabelecimentosResponse(mes, relatorios.maioresEstabelecimentos(mes, limite, usuarioId));
    }

    private static GastosResponse.Item item(GastoPorCategoria gasto, int meses) {
        CategoriaResponse categoria = gasto.categoriaId() == null
                ? null : new CategoriaResponse(gasto.categoriaId(), gasto.nome());
        return new GastosResponse.Item(categoria, gasto.total(),
                MediaMensal.calcular(gasto.totalAnterior(), meses));
    }
}
