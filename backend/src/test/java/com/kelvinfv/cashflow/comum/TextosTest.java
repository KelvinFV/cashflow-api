package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class TextosTest {

    static Stream<Arguments> textos() {
        return Stream.of(
                Arguments.of("acentos e cedilha", "Alimentação à vista, pinguim ü", "ALIMENTACAO A VISTA, PINGUIM U"),
                Arguments.of("acento já separado da letra", "Cafe\u0301", "CAFE"),
                Arguments.of("eszett", "Straße", "STRASSE"),
                Arguments.of("espaço não separável", "\u00A0Pix\u00A0Ana\u00A0", "PIX ANA"),
                Arguments.of("espaços repetidos", "  Pix \t \n  Ana  ", "PIX ANA"),
                Arguments.of("vazio", "", ""),
                Arguments.of("só espaços", " \u00A0\t", ""),
                Arguments.of("só um acento solto", "\u0301", ""),
                Arguments.of("acento solto entre espaços", "Pix \u0301 Ana", "PIX ANA"),
                Arguments.of("símbolos ficam como estão", "50% a_b\\c", "50% A_B\\C"),
                Arguments.of("emoji fica inteiro", "Pizza \uD83C\uDF55", "PIZZA \uD83C\uDF55"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("textos")
    void deveNormalizar(String caso, String texto, String esperado) {
        assertThat(Textos.normalizar(texto)).isEqualTo(esperado);
        assertThat(Textos.normalizar(esperado)).as("normalizar de novo não muda nada").isEqualTo(esperado);
    }

    static Stream<Arguments> pontas() {
        String familia = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67";
        // Bandeira da Inglaterra: termina em caracteres invisíveis (tags) que fazem parte do emoji.
        String inglaterra = "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F";
        return Stream.of(
                Arguments.of("espaços comuns", " \t Pix  Ana \n", "Pix  Ana"),
                Arguments.of("espaços não separáveis", "\u00A0\u2007Pix\u00A0Ana\u202F", "Pix\u00A0Ana"),
                Arguments.of("invisíveis só nas pontas", "\uFEFF\u200BPix\u200BAna\u2060 \u200B", "Pix\u200BAna"),
                Arguments.of("só invisíveis", "\u200B\u200D\u00AD\u3164\u2800", ""),
                Arguments.of("tags sem emoji", "\uDB40\uDC67\uDB40\uDC7F", ""),
                Arguments.of("emoji composto", " " + familia + " ", familia),
                Arguments.of("bandeira", " " + inglaterra + " ", inglaterra),
                Arguments.of("coração com seletor de variação", "\u2764\uFE0F", "\u2764\uFE0F"),
                Arguments.of("caractere de controle fica, para ser recusado", "\u0000", "\u0000"),
                Arguments.of("nulo", null, null));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pontas")
    void deveApararAsPontas(String caso, String texto, String esperado) {
        assertThat(Textos.aparar(texto)).isEqualTo(esperado);
    }
}
