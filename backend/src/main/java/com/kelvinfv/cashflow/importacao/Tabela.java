package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.List;

/**
 * Os registros do arquivo separados em cabeçalho e dados. Alguns bancos escrevem um preâmbulo (nome, agência, período)
 * antes do cabeçalho: essas linhas são puladas. A análise, a prévia e a confirmação usam esta mesma separação.
 */
record Tabela(List<RegistroCsv> puladas, RegistroCsv cabecalho, List<RegistroCsv> dados) {

    /** O cabeçalho só é procurado nas primeiras linhas do arquivo. */
    static final int LINHAS_ATE_O_CABECALHO = 20;

    /** Sem cabeçalho, tudo é dado. Se nenhuma linha tiver os nomes esperados, o cabeçalho é a primeira. */
    static Tabela separar(List<RegistroCsv> registros, boolean temCabecalho) {
        if (!temCabecalho || registros.isEmpty()) {
            return new Tabela(List.of(), null, registros);
        }
        int posicao = Math.max(0, posicaoDoCabecalho(registros));
        return new Tabela(registros.subList(0, posicao), registros.get(posicao),
                registros.subList(posicao + 1, registros.size()));
    }

    /** Se o arquivo parece ter cabeçalho: uma linha com os nomes esperados, ou a primeira só com textos. */
    static boolean pareceTerCabecalho(List<RegistroCsv> registros) {
        return posicaoDoCabecalho(registros) >= 0 || !registros.isEmpty() && soTemNomes(registros.getFirst());
    }

    /** Até a última coluna com nome: um separador sobrando no fim do cabeçalho não cria uma coluna. */
    int colunasComNome() {
        return cabecalho == null ? 0 : cabecalho.colunasPreenchidas();
    }

    private static int posicaoDoCabecalho(List<RegistroCsv> registros) {
        for (int i = 0; i < registros.size() && registros.get(i).numero() <= LINHAS_ATE_O_CABECALHO; i++) {
            if (soTemNomes(registros.get(i)) && new NomesDeColuna(registros.get(i).campos()).identificamOExtrato()) {
                return i;
            }
        }
        return -1;
    }

    /** Uma data ou um valor na linha mostra que ela é do preâmbulo ou dos dados ("Data de emissão;01/12/2026"). */
    private static boolean soTemNomes(RegistroCsv registro) {
        return registro.valido() && registro.campos().stream().map(Textos::aparar).noneMatch(
                campo -> LeitorDeData.ler(campo).isPresent() || LeitorDeValor.pareceValor(campo));
    }
}
