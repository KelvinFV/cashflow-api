package com.kelvinfv.cashflow.importacao;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Lê um valor em reais, como "-R$ 1.234,56", e devolve centavos. Não passa por double em nenhum momento. */
final class LeitorDeValor {

    /** Sinal antes ou depois do R$; milhar em grupos de três, se houver; até duas casas decimais. */
    private static final String FORMATO =
            "([+-]?) ?(?:R\\$)? ?([+-]?) ?([0-9]{1,3}(?:MILHAR[0-9]{3})+|[0-9]+)(?:DECIMAL([0-9]{1,2}))?";

    private static final Pattern COM_VIRGULA =
            Pattern.compile(FORMATO.replace("MILHAR", "\\.").replace("DECIMAL", ","));
    private static final Pattern COM_PONTO =
            Pattern.compile(FORMATO.replace("MILHAR", ",").replace("DECIMAL", "\\."));

    /** Inclui os espaços não separáveis, comuns depois do R$. */
    private static final Pattern ESPACOS = Pattern.compile("[\\p{Zs}\\t]+");

    private static final char MENOS_UNICODE = '\u2212';

    /** Bem acima do maior valor aceito, para o resultado sempre caber em um long. */
    private static final int TAMANHO_MAXIMO = 30;
    private static final int MAXIMO_DE_DIGITOS = 16;

    private LeitorDeValor() {
    }

    /** Se dá para ler com alguma das duas formas de separar os centavos. */
    static boolean pareceValor(String texto) {
        return ler(texto, SeparadorDecimal.VIRGULA).isPresent() || ler(texto, SeparadorDecimal.PONTO).isPresent();
    }

    /** Se é um valor em reais inteiros, como "12" ou "1.234". */
    static boolean semCasasDecimais(String texto) {
        return Stream.of(SeparadorDecimal.values())
                .map(decimal -> partes(texto, decimal))
                .anyMatch(partes -> partes.isPresent() && partes.get().group(4) == null);
    }

    /** Vazio se o texto não for um valor no formato pedido, inclusive com mais de duas casas decimais. */
    static OptionalLong ler(String texto, SeparadorDecimal decimal) {
        Optional<Matcher> lido = partes(texto, decimal);
        if (lido.isEmpty()) {
            return OptionalLong.empty();
        }
        Matcher partes = lido.get();
        String reais = partes.group(3).replaceAll("[.,]", "");
        if (reais.length() > MAXIMO_DE_DIGITOS) {
            return OptionalLong.empty();
        }
        String centavos = partes.group(4) == null ? "0" : partes.group(4);
        long valor = new BigDecimal(reais + "." + centavos).movePointRight(2).longValueExact();
        boolean negativo = (partes.group(1) + partes.group(2)).equals("-");
        return OptionalLong.of(negativo ? -valor : valor);
    }

    private static Optional<Matcher> partes(String texto, SeparadorDecimal decimal) {
        if (texto.length() > TAMANHO_MAXIMO) {
            return Optional.empty();
        }
        String limpo = ESPACOS.matcher(texto.replace(MENOS_UNICODE, '-')).replaceAll(" ").strip();
        Matcher partes = (decimal == SeparadorDecimal.VIRGULA ? COM_VIRGULA : COM_PONTO).matcher(limpo);
        boolean doisSinais = partes.matches() && !partes.group(1).isEmpty() && !partes.group(2).isEmpty();
        return partes.matches() && !doisSinais ? Optional.of(partes) : Optional.empty();
    }
}
