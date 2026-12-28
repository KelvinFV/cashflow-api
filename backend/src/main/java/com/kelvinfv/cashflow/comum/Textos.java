package com.kelvinfv.cashflow.comum;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Textos {

    /** Recusa caracteres de controle (o PostgreSQL não aceita NUL) e surrogates soltos. */
    public static final String SEM_CONTROLE = "[^\\p{Cc}\\p{Cs}]*";

    private static final Pattern ACENTOS = Pattern.compile("\\p{M}+");

    /** Com a flag, \s inclui o espaço não separável (U+00A0), comum em extratos. */
    private static final Pattern ESPACOS = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private Textos() {
    }

    /**
     * Tira das pontas os espaços, inclusive os não separáveis, e os caracteres invisíveis. No meio nada muda:
     * o U+200D, por exemplo, une emojis compostos. Texto só com invisíveis fica vazio.
     */
    public static String aparar(String texto) {
        if (texto == null) {
            return null;
        }
        int inicio = 0;
        while (inicio < texto.length()) {
            int caractere = texto.codePointAt(inicio);
            if (!espacoOuInvisivel(caractere) && !tag(caractere)) {
                break;
            }
            inicio += Character.charCount(caractere);
        }
        // No fim, as tags ficam: são elas que terminam os emojis de bandeira (ex.: Inglaterra).
        int fim = texto.length();
        while (fim > inicio && espacoOuInvisivel(texto.charAt(fim - 1))) {
            fim--;
        }
        return texto.substring(inicio, fim);
    }

    /** Com ponto de milhar, como em 50.000. */
    public static String comMilhar(int numero) {
        return String.format(Locale.ROOT, "%,d", numero).replace(',', '.');
    }

    /**
     * Forma usada para comparar textos: maiúsculas, sem acento e com espaços simples.
     * Os resultados ficam gravados no banco; mudar esta regra exige recalcular as colunas *_normalizada.
     */
    public static String normalizar(String texto) {
        String separado = Normalizer.normalize(texto.toUpperCase(Locale.ROOT), Normalizer.Form.NFD);
        String semAcento = ACENTOS.matcher(separado).replaceAll("");
        return ESPACOS.matcher(semAcento).replaceAll(" ").strip();
    }

    /** Quanto o texto ocupa no banco, sem contar a compressão. */
    public static int bytes(String texto) {
        return texto.getBytes(StandardCharsets.UTF_8).length;
    }

    private static boolean espacoOuInvisivel(int c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c)
                || c >= 0x200B && c <= 0x200F || c >= 0x202A && c <= 0x202E || c >= 0x2060 && c <= 0x206F
                || c == 0x00AD || c == 0x061C || c == 0x180E || c == 0xFEFF
                // Letras e símbolos sem desenho: preenchimento do hangul e braille vazio.
                || c == 0x115F || c == 0x1160 || c == 0x3164 || c == 0xFFA0 || c == 0x2800;
    }

    private static boolean tag(int c) {
        return c >= 0xE0000 && c <= 0xE007F;
    }
}
