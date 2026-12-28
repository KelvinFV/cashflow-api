package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Procura o perfil salvo a partir de um arquivo com este mesmo cabeçalho. Conseguir ler as linhas não basta: o layout
 * de outro banco poderia ler o saldo no lugar do valor, ou inverter os sinais, sem nenhum erro.
 */
final class EscolhaDePerfil {

    private EscolhaDePerfil() {
    }

    /** Vazio se nenhum servir, ou se dois perfis com o mesmo cabeçalho leem o arquivo de formas diferentes. */
    static Optional<Perfil> escolher(AnalisadorDeArquivo.Analise analise, List<Perfil> perfis) {
        if (!analise.sugestao().temCabecalho()) {
            return Optional.empty();
        }
        List<String> cabecalho = normalizar(analise.colunas());
        List<Perfil> iguais = perfis.stream()
                .filter(perfil -> perfil.getLayout().temCabecalho()
                        && perfil.getLayout().separador() == analise.sugestao().separador()
                        && normalizar(perfil.getCabecalho()).equals(cabecalho)
                        && cobreOLayout(cabecalho, perfil.getLayout()))
                .toList();
        boolean umLayoutSo = iguais.stream().map(Perfil::getLayout).distinct().count() == 1;
        return umLayoutSo ? Optional.of(iguais.getFirst()) : Optional.empty();
    }

    /**
     * Os "Coluna N" do fim saem porque não são do cabeçalho: a análise os cria quando alguma linha de dados tem
     * colunas a mais, e isso muda de um arquivo para outro.
     */
    private static List<String> normalizar(List<String> colunas) {
        List<String> nomes = new ArrayList<>(colunas.stream().map(Textos::normalizar).toList());
        while (!nomes.isEmpty() && nomes.getLast().equals("COLUNA " + nomes.size())) {
            nomes.removeLast();
        }
        return nomes;
    }

    /** Um título solto na primeira linha ("Extrato") pode ser igual em bancos diferentes: não identifica o arquivo. */
    private static boolean cobreOLayout(List<String> cabecalho, Layout layout) {
        return layout.colunasUsadas().stream().allMatch(coluna -> coluna < cabecalho.size());
    }
}
