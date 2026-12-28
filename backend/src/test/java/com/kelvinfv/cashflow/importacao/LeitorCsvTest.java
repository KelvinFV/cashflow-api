package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LeitorCsvTest {

    @ParameterizedTest
    @ValueSource(strings = {"\n", "\r\n", "\r"})
    void deveSepararLinhasENumerarPelaLinhaFisica(String quebra) {
        List<RegistroCsv> registros = ler(String.join(quebra, "a;b", "", "  ;", "c;d", "e;"));

        assertThat(registros).containsExactly(certo(1, "a", "b"), certo(4, "c", "d"), certo(5, "e", ""));
    }

    @Test
    void naoDeveCriarRegistroPelaQuebraFinal() {
        assertThat(ler("a;b\r\n")).containsExactly(certo(1, "a", "b"));
        assertThat(ler("\n\n")).isEmpty();
    }

    @Test
    void deveAceitarSeparadorAspasEQuebraDentroDasAspas() {
        assertThat(ler("\"x;y\";\"diz \"\"oi\"\"\";\"duas\r\nlinhas\"\nfim;1;\"\""))
                .containsExactly(certo(1, "x;y", "diz \"oi\"", "duas\nlinhas"), certo(3, "fim", "1", ""));
    }

    @Test
    void deveTratarAspasNoMeioDoCampoComoTexto() {
        assertThat(ler("TV 32\";10")).containsExactly(certo(1, "TV 32\"", "10"));
    }

    /** A aspa solta não pode esconder as linhas seguintes dentro de um campo só. */
    @Test
    void deveIsolarNaLinhaAsAspasSemFechar() {
        assertThat(ler("a;1\nb;\"2\nc;3\nd;4")).containsExactly(
                certo(1, "a", "1"), errado(2), certo(3, "c", "3"), certo(4, "d", "4"));
        assertThat(ler("b;\"2\nc;\"3\"\nd;4")).containsExactly(
                errado(1), certo(2, "c", "3"), certo(3, "d", "4"));
        assertThat(ler("\"a\"x;1\nb;2")).containsExactly(errado(1), certo(2, "b", "2"));
    }

    @Test
    void deveLimitarAsLinhasDeUmRegistro() {
        String dentroDoLimite = "\"" + "x\n".repeat(9) + "\";1\nfim;2";
        assertThat(ler(dentroDoLimite)).extracting(RegistroCsv::numero, RegistroCsv::valido)
                .containsExactly(tuple(1, true),
                        tuple(11, true));

        // A aspa só fecha 20 linhas depois, em um lugar que seria válido.
        List<RegistroCsv> registros = ler("a;\"1\n" + "b;2\n".repeat(20) + "c\";3");
        assertThat(registros).hasSize(22);
        assertThat(registros.getFirst()).isEqualTo(errado(1));
        assertThat(registros.getLast()).isEqualTo(certo(22, "c\"", "3"));
    }

    @Test
    void devePararNoMaximoDeRegistros() {
        assertThat(LeitorCsv.ler("a\nb\nc\nd", Separador.VIRGULA, 2)).containsExactly(certo(1, "a"), certo(2, "b"));
    }

    @Test
    void deveGuardarNoMaximoCinquentaColunas() {
        assertThat(ler("x" + ";".repeat(1000)).getFirst().campos()).hasSize(50);
    }

    /** Cada linha abre aspas que só acabam no fim: sem limite, o tempo cresceria com o quadrado do tamanho. */
    @Test
    void deveLerArquivoHostilEmTempoProporcionalAoTamanho() {
        String hostil = "a\";\"\n".repeat(170_000);

        Assertions.assertTimeout(Duration.ofSeconds(3), () -> LeitorCsv.ler(hostil, Separador.PONTO_E_VIRGULA, 5_002));
    }

    private static List<RegistroCsv> ler(String texto) {
        return LeitorCsv.ler(texto, Separador.PONTO_E_VIRGULA, 5_000);
    }

    private static RegistroCsv certo(int numero, String... campos) {
        return new RegistroCsv(numero, List.of(campos), null);
    }

    private static RegistroCsv errado(int numero) {
        return new RegistroCsv(numero, List.of(), LeitorCsv.ERRO_DE_ASPAS);
    }
}
