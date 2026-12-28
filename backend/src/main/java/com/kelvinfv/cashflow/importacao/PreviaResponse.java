package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.categorias.CategoriaResponse;
import com.kelvinfv.cashflow.comum.Textos;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;

public record PreviaResponse(long novas, long duplicadas, long erros, List<Linha> linhas) {

    /** Palavras inteiras, para não avisar em nomes como "Totalpass". Um banco escreve "S A L D O". */
    private static final Pattern SALDO_OU_TOTAL = Pattern.compile("(?:SALDOS?|S A L D O|TOTAL|TOTAIS)(?![A-Z0-9])");

    public record Linha(int numero, Situacao situacao, String motivo, String aviso, LocalDate data,
            String descricao, Long valorCentavos, CategoriaResponse categoria) {

        /** Muitos extratos trazem linhas de saldo e de total no meio das transações, com data e valor. */
        private static String aviso(LinhaConferida conferida) {
            if (conferida.situacao() != Situacao.NOVA) {
                return null;
            }
            return SALDO_OU_TOTAL.matcher(Textos.normalizar(conferida.linha().descricao())).lookingAt()
                    ? "Parece um saldo ou total, e não uma transação." : conferida.linha().aviso();
        }

        private static Linha de(LinhaConferida conferida) {
            LinhaLida linha = conferida.linha();
            return new Linha(linha.numero(), conferida.situacao(), linha.motivo(), aviso(conferida),
                    linha.data(), linha.descricao(), linha.valorCentavos(),
                    conferida.categoria() == null ? null : CategoriaResponse.de(conferida.categoria()));
        }
    }

    static PreviaResponse de(List<LinhaConferida> linhas) {
        return new PreviaResponse(contar(Situacao.NOVA, linhas), contar(Situacao.DUPLICADA, linhas),
                contar(Situacao.ERRO, linhas), linhas.stream().map(Linha::de).toList());
    }

    private static long contar(Situacao situacao, List<LinhaConferida> linhas) {
        return linhas.stream().filter(linha -> linha.situacao() == situacao).count();
    }
}
