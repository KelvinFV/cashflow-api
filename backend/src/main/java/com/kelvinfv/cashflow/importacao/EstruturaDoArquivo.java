package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Compara a quantidade de colunas de cada linha com a do arquivo. Em um CSV separado por vírgula, "-12,50" ou uma
 * descrição com vírgula sem aspas viram campos a mais, e o valor lido seria outro. Na dúvida, a linha é recusada.
 */
final class EstruturaDoArquivo {

    private static final Pattern COMECA_COM_DIGITO = Pattern.compile("[0-9].*", Pattern.DOTALL);

    /** O fim de "12,50", com ou sem sinal ou letra depois ("50-", "50 D"). */
    private static final Pattern CENTAVOS = Pattern.compile("[0-9]{2}[^0-9]*");

    /** O fim de "12,5", quando a coluna escolhida como valor é a segunda parte dele. */
    private static final Pattern RESTO_DE_CENTAVOS = Pattern.compile("[0-9]+[^0-9.]*");

    /** O fim e o começo de "1,234.56": o milhar só é partido depois de um a três dígitos. */
    private static final Pattern RESTO_DE_MILHAR = Pattern.compile("[0-9]{3}\\.[0-9].*");
    private static final Pattern COMECO_DE_MILHAR = Pattern.compile("[^0-9]*[0-9]{1,3}");

    private final boolean virgula;

    /** Nulo se não há cabeçalho ou se ele não cobre as colunas usadas, como um título solto na primeira linha. */
    private final RegistroCsv cabecalho;
    private final int maisComum;

    /** Se toda linha tem ao menos as colunas do cabeçalho. Só assim ter a mesma quantidade prova que nada se partiu. */
    private final boolean linhasCompletas;

    /** Se todas as linhas têm uma vírgula a mais no fim, e só ela: é o jeito do banco escrever, e não um valor partido. */
    private final boolean virgulaSobrandoEmTodas;

    EstruturaDoArquivo(Separador separador, Tabela tabela, Collection<Integer> colunasUsadas) {
        this.virgula = separador == Separador.VIRGULA;
        boolean cobre = colunasUsadas.stream().allMatch(coluna -> coluna < tabela.colunasComNome());
        this.cabecalho = cobre ? tabela.cabecalho() : null;
        // Um rodapé como "Total,900.00" já é recusado por faltar coluna e não diz nada sobre as outras linhas.
        int minimo = colunasUsadas.stream().mapToInt(coluna -> coluna + 1).max().orElse(0);
        List<RegistroCsv> linhas = tabela.dados().stream()
                .filter(registro -> registro.valido() && registro.campos().size() >= minimo).toList();
        List<Integer> tamanhos = linhas.stream().map(registro -> registro.campos().size()).toList();
        this.maisComum = maisComum(tamanhos);
        // No máximo de colunas, o leitor descarta as que passam, e a contagem deixa de provar algo.
        this.linhasCompletas = cabecalho != null && cabecalho.campos().size() < Layout.MAXIMO_COLUNAS
                && tamanhos.stream().allMatch(tamanho -> tamanho >= cabecalho.colunasPreenchidas());
        this.virgulaSobrandoEmTodas = cabecalho != null && linhas.stream().allMatch(registro ->
                registro.campos().size() == cabecalho.campos().size() + 1 && campo(registro, cabecalho.campos().size())
                        .isEmpty());
    }

    /** Recusa a linha com colunas a mais ou, sem cabeçalho, com uma quantidade diferente da maioria. */
    void conferir(RegistroCsv registro, Integer colunaValor) {
        if (cabecalho != null) {
            boolean temConteudoAMais = registro.colunasPreenchidas() > cabecalho.colunasPreenchidas();
            boolean temVirgulaSuspeita =
                    virgula && passaDoCabecalho(registro) && !soSobrouSeparador(registro, colunaValor);
            if (temConteudoAMais || temVirgulaSuspeita) {
                throw new LinhaInvalidaException(
                        "A linha tem mais colunas que o cabeçalho. Talvez falte colocar um texto ou valor entre aspas.");
            }
        } else if (virgula && registro.campos().size() != maisComum) {
            throw new LinhaInvalidaException("A quantidade de colunas é diferente da maioria das linhas. Talvez falte "
                    + "colocar um texto ou valor entre aspas.");
        }
    }

    boolean recusa(RegistroCsv registro, Integer colunaValor) {
        try {
            conferir(registro, colunaValor);
            return false;
        } catch (LinhaInvalidaException erro) {
            return true;
        }
    }

    /**
     * Se a coluna parece ter só uma parte do valor. Quando a contagem prova que a linha está inteira, um inteiro
     * seguido de número é aceito ("45,1234" em Valor e Documento), menos com dois dígitos, que parecem centavos.
     */
    boolean valorPartido(RegistroCsv registro, int coluna) {
        if (!virgula) {
            return false;
        }
        if (linhasCompletas && !passaDoCabecalho(registro)) {
            return LeitorDeValor.semCasasDecimais(campo(registro, coluna))
                    && CENTAVOS.matcher(campo(registro, coluna + 1)).matches();
        }
        return valorAmbiguo(registro, coluna);
    }

    /** Se o valor e um dos campos ao lado podem ser as duas partes de um valor só. Em linha aceita, vira aviso. */
    boolean valorAmbiguo(RegistroCsv registro, int coluna) {
        if (!virgula) {
            return false;
        }
        String anterior = coluna == 0 ? "" : campo(registro, coluna - 1);
        String valor = campo(registro, coluna);
        String seguinte = campo(registro, coluna + 1);
        boolean inteiro = LeitorDeValor.semCasasDecimais(valor);
        boolean continuaDepois = inteiro && LeitorDeData.ler(seguinte).isEmpty()
                && (COMECA_COM_DIGITO.matcher(seguinte).matches() || LeitorDeValor.pareceValor(seguinte));
        boolean comecouAntes = LeitorDeValor.semCasasDecimais(anterior)
                && (RESTO_DE_CENTAVOS.matcher(valor).matches()
                || COMECO_DE_MILHAR.matcher(anterior).matches() && RESTO_DE_MILHAR.matcher(valor).matches());
        return continuaDepois || comecouAntes;
    }

    private boolean passaDoCabecalho(RegistroCsv registro) {
        return registro.campos().size() > cabecalho.campos().size();
    }

    /**
     * A vírgula sobrando no fim só é tolerada se o valor vem em uma coluna só e tem centavos. Se há outra coluna
     * depois dele, todas as linhas precisam ser assim: em uma só, poderia ser uma descrição com vírgula que empurrou
     * o valor para o lado.
     */
    private boolean soSobrouSeparador(RegistroCsv registro, Integer colunaValor) {
        return colunaValor != null
                && (virgulaSobrandoEmTodas || colunaValor == cabecalho.colunasPreenchidas() - 1)
                && !LeitorDeValor.semCasasDecimais(campo(registro, colunaValor));
    }

    private static String campo(RegistroCsv registro, int coluna) {
        return Textos.aparar(registro.campo(coluna));
    }

    /** No empate, a menor: a linha com campos a mais é a suspeita. */
    private static int maisComum(List<Integer> tamanhos) {
        Map<Integer, Long> quantas = tamanhos.stream()
                .collect(Collectors.groupingBy(Function.identity(), TreeMap::new, Collectors.counting()));
        return quantas.isEmpty() ? 0
                : Collections.max(quantas.entrySet(), Map.Entry.<Integer, Long>comparingByValue()
                        .thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder()))).getKey();
    }
}
