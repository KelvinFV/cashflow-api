package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Reconhece as colunas pelo nome no cabeçalho. Compara palavras inteiras, sem acento e em maiúsculas. "Valor Débito"
 * é o débito, e não o valor; uma coluna de saldo nunca é o valor de uma transação.
 */
final class NomesDeColuna {

    /** Do mais específico para o mais genérico. */
    private static final List<String> DATA = List.of("DATA", "DATE", "DT", "DIA");
    private static final List<String> DESCRICAO = List.of("DESCRICAO", "HISTORICO", "ESTABELECIMENTO",
            "LANCAMENTO", "DESCRIPTION", "MERCHANT", "DETALHES", "DETALHE", "TITULO", "TITLE", "MEMO");
    private static final List<String> VALOR = List.of("VALOR", "AMOUNT", "VALUE", "QUANTIA", "MONTANTE");
    private static final List<String> DEBITO = List.of("DEBITO", "DEBITOS", "DEBIT", "SAIDA", "SAIDAS");
    private static final List<String> CREDITO = List.of("CREDITO", "CREDITOS", "CREDIT", "ENTRADA", "ENTRADAS");
    private static final List<String> SALDO = List.of("SALDO", "SALDOS", "BALANCE");

    /** O R$ não pode ser o fim de outra sigla, como AR$. */
    private static final Pattern REAIS = Pattern.compile("(?<![A-Z])R\\$|\\bBRL\\b");
    private static final Pattern OUTRA_MOEDA = Pattern.compile(
            "[A-Z]{2,}\\$|U\\$|€|£|\\b(?:USD|EUR|GBP|ARS|DOLAR|DOLARES|EURO|EUROS)\\b");

    private final List<String> nomes;

    NomesDeColuna(List<String> nomes) {
        this.nomes = nomes.stream().map(Textos::normalizar).toList();
    }

    int quantidade() {
        return nomes.size();
    }

    Integer data(IntPredicate serve) {
        return procurar(DATA, serve);
    }

    Integer descricao(IntPredicate serve) {
        return procurar(DESCRICAO, serve);
    }

    /**
     * As colunas que podem ser o valor. Fica só uma se ela tem o nome exato, ou se é a única em reais e as outras
     * dizem outra moeda. Com mais de uma ("Valor original" e "Valor pago"), a pessoa escolhe.
     */
    List<Integer> valores(IntPredicate serve) {
        IntPredicate podeSer = serve.and(coluna -> !enganaComoValor(coluna));
        Integer exata = deNomeIgual(VALOR, podeSer);
        if (exata != null) {
            return List.of(exata);
        }
        List<Integer> candidatas = IntStream.range(0, nomes.size())
                .filter(coluna -> contem(coluna, VALOR) && podeSer.test(coluna)).boxed().toList();
        List<Integer> emReais = candidatas.stream().filter(coluna -> cita(coluna, REAIS)).toList();
        boolean outrasEmOutraMoeda = candidatas.stream()
                .allMatch(coluna -> cita(coluna, REAIS) || cita(coluna, OUTRA_MOEDA));
        return emReais.size() == 1 && outrasEmOutraMoeda ? emReais : candidatas;
    }

    Integer debito(IntPredicate serve) {
        return procurar(DEBITO, serve.and(this::debito));
    }

    Integer credito(IntPredicate serve) {
        return procurar(CREDITO, serve.and(this::credito));
    }

    /** O conteúdo destas colunas parece um valor, mas usá-lo como valor único erraria o número ou o sinal. */
    boolean enganaComoValor(int coluna) {
        return saldo(coluna) || debito(coluna) || credito(coluna);
    }

    /** Tem uma coluna de data e outra de valor, ou o par débito e crédito: é a linha do cabeçalho. */
    boolean identificamOExtrato() {
        Integer data = data(coluna -> true);
        if (data == null) {
            return false;
        }
        IntPredicate outra = coluna -> coluna != data;
        return !valores(outra).isEmpty() || debito(outra) != null && credito(outra) != null;
    }

    private boolean saldo(int coluna) {
        return contem(coluna, SALDO);
    }

    /** "Débito/Crédito" em uma coluna só não é nenhum dos dois. */
    private boolean debito(int coluna) {
        return contem(coluna, DEBITO) && !contem(coluna, CREDITO) && !saldo(coluna);
    }

    private boolean credito(int coluna) {
        return contem(coluna, CREDITO) && !contem(coluna, DEBITO) && !saldo(coluna);
    }

    private boolean contem(int coluna, List<String> procurados) {
        return palavras(coluna).stream().anyMatch(procurados::contains);
    }

    private boolean cita(int coluna, Pattern moeda) {
        return moeda.matcher(nomes.get(coluna)).find();
    }

    private List<String> palavras(int coluna) {
        return List.of(nomes.get(coluna).split("[^A-Z0-9]+"));
    }

    /** O nome igual ganha do nome que só contém a palavra ("Valor" antes de "Valor original"). */
    private Integer procurar(List<String> procurados, IntPredicate serve) {
        Integer exata = deNomeIgual(procurados, serve);
        if (exata != null) {
            return exata;
        }
        for (String procurado : procurados) {
            Integer coluna = primeira(i -> palavras(i).contains(procurado) && serve.test(i));
            if (coluna != null) {
                return coluna;
            }
        }
        return null;
    }

    private Integer deNomeIgual(List<String> procurados, IntPredicate serve) {
        for (String procurado : procurados) {
            Integer coluna = primeira(i -> nomes.get(i).equals(procurado) && serve.test(i));
            if (coluna != null) {
                return coluna;
            }
        }
        return null;
    }

    private Integer primeira(IntPredicate condicao) {
        for (int coluna = 0; coluna < nomes.size(); coluna++) {
            if (condicao.test(coluna)) {
                return coluna;
            }
        }
        return null;
    }
}
