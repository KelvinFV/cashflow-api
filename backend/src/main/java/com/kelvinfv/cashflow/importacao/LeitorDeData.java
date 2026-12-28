package com.kelvinfv.cashflow.importacao;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lê dd/MM/yyyy ou yyyy-MM-dd, com ou sem a hora depois. O formato é reconhecido em cada valor. */
final class LeitorDeData {

    /** STRICT recusa 31/02, que o padrão trocaria por 28/02. "uuuu" é o ano sem depender da era. */
    private static final DateTimeFormatter BRASILEIRA =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    /** A hora é conferida e descartada. Com fuso horário o texto é recusado, porque o dia poderia ser outro. */
    private static final Pattern FORMATO =
            Pattern.compile("([0-9/-]{10})(?:[ T](?:[01]?[0-9]|2[0-3]):[0-5][0-9](?::[0-5][0-9])?)?");

    private LeitorDeData() {
    }

    static Optional<LocalDate> ler(String texto) {
        Matcher partes = FORMATO.matcher(texto);
        if (!partes.matches()) {
            return Optional.empty();
        }
        String data = partes.group(1);
        try {
            return Optional.of(data.charAt(2) == '/' ? LocalDate.parse(data, BRASILEIRA) : LocalDate.parse(data));
        } catch (DateTimeException erro) {
            return Optional.empty();
        }
    }
}
