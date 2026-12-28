package com.kelvinfv.cashflow.importacao;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Transforma os bytes do arquivo em texto. */
final class TextoDoArquivo {

    /** Contém o Latin-1 e acrescenta símbolos como o travessão e as aspas curvas. */
    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");

    private static final char BOM = '\uFEFF';

    private TextoDoArquivo() {
    }

    static String decodificar(byte[] bytes) {
        String texto = decodificarSemConferir(bytes);
        if (texto.isBlank()) {
            throw new ArquivoInvalidoException("O arquivo está vazio.");
        }
        if (binario(texto)) {
            throw new ArquivoInvalidoException("O arquivo não é um CSV de texto.");
        }
        return texto;
    }

    /** Texto acentuado em Windows-1252 quase nunca é UTF-8 válido, então basta tentar UTF-8 primeiro. */
    private static String decodificarSemConferir(byte[] bytes) {
        try {
            // newDecoder() recusa bytes inválidos; new String(bytes, UTF_8) os trocaria sem avisar.
            String texto = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return !texto.isEmpty() && texto.charAt(0) == BOM ? texto.substring(1) : texto;
        } catch (CharacterCodingException erro) {
            return new String(bytes, WINDOWS_1252);
        }
    }

    /** NUL nunca aparece em texto. Poucos caracteres de controle soltos viram erro só na linha deles. */
    private static boolean binario(String texto) {
        long controles = texto.chars().filter(c -> c < ' ' && c != '\t' && c != '\r' && c != '\n').count();
        return texto.indexOf('\0') >= 0 || controles * 100 > texto.length();
    }
}
