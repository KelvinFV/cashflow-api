package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Em um CSV separado por vírgula, um valor sem aspas sai com os centavos certos ou como ERRO, nunca com outro valor. */
class ValorPartidoTest {

    private static final String COM_SALDO = "Data,Descrição,Valor,Saldo";

    /** O "/" separa as linhas do arquivo. O resultado é o da última; "-" é ERRO. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        // Os três casos da revisão.
        "01/12/2026,PADARIA,-12,5,|VIRGULA|-",
        "01/12/2026,MERCADO,1,234.56,|PONTO|-",
        "01/12/2026,LOJA RUA X, 45,-12.50,|PONTO|-",
        // Outros formatos do mesmo problema.
        "01/12/2026,PADARIA,-12,50,|VIRGULA|-",
        "01/12/2026,PADARIA,-12,50,900,00|VIRGULA|-",
        "01/12/2026,MERCADO,1.234,56,|VIRGULA|-",
        "01/12/2026,MERCADO,1,234,567.89,|PONTO|-",
        "01/12/2026,MERCADO,R$ 1.234,5,|VIRGULA|-",
        "01/12/2026,MERCADO,-R$ 12,50,|VIRGULA|-",
        "01/12/2026,MERCADO,12,50-,|VIRGULA|-",
        "01/12/2026,MERCADO,12,50-|VIRGULA|-",
        "01/12/2026,MERCADO,12,50 D|VIRGULA|-",
        "01/12/2026,MERCADO,(12,50),|VIRGULA|-",
        "01/12/2026,LOJA RUA X, 45,-12.50,900.00|PONTO|-",
        // Uma linha mais curta mostra que o saldo pode faltar: ter quatro colunas não prova que esta está inteira.
        "01/12/2026,FEIRA,-30/01/12/2026,PADARIA,-12,5|VIRGULA|-",
        "01/12/2026,FEIRA,30.00/01/12/2026,MERCADO,1,234.56|PONTO|-",
        "01/12/2026,FEIRA,30.00/01/12/2026,LOJA RUA X, 45,-12.50|PONTO|-",
        // Sem ambiguidade.
        "01/12/2026,PADARIA,\"-12,5\",|VIRGULA|-1250",
        "01/12/2026,MERCADO,\"1,234.56\",|PONTO|123456",
        "01/12/2026,\"LOJA RUA X, 45\",-12.50,900.00|PONTO|-1250",
        "01/12/2026,PADARIA,-12,900.00|PONTO|-1200",
        "01/12/2026,PADARIA,-12,|VIRGULA|-1200",
        "01/12/2026,PADARIA,-12.50|PONTO|-1250",
        // A vírgula sobrando em todas as linhas é aceita; só em algumas, pode ser de uma descrição.
        "01/12/2026,PADARIA,-12.50,900.00,|PONTO|-1250",
        "01/12/2026,FEIRA,-30.00,900.00,/01/12/2026,PADARIA,-12.50,900.00,|PONTO|-1250",
        "01/12/2026,FEIRA,-30.00,900.00,/01/12/2026,PADARIA,-12,900.00,|PONTO|-",
        "01/12/2026,FEIRA,-30.00,900.00/01/12/2026,PADARIA,-12.50,900.00,|PONTO|-",
        "01/12/2026,FEIRA,-30.00,900.00,x/01/12/2026,PADARIA,-12.50,900.00,|PONTO|-",
        "01/12/2026,FEIRA,-30.00,900.00,,/01/12/2026,PADARIA,-12.50,900.00,|PONTO|-"
    })
    void deveConferirPeloCabecalho(String linhas, SeparadorDecimal decimal, Long centavos) {
        conferir(COM_SALDO + "/" + linhas, unico(decimal, true), centavos);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "Data,Descrição,Valor/01/12/2026,PADARIA,-12,5|VIRGULA|-",
        "Data,Descrição,Valor/01/12/2026,MERCADO,1,234.56|PONTO|-",
        "Data,Descrição,Valor/01/12/2026,LOJA RUA X, 45,-12.50|PONTO|-",
        "Data,Descrição,Valor/01/12/2026,PADARIA,-12,|VIRGULA|-",
        "Data,Descrição,Valor/01/12/2026,PADARIA,-12.50,|PONTO|-1250",
        "Data,Descrição,Valor/01/12/2026,PADARIA,-12.50,,|PONTO|-1250",
        "Data,Descrição,Valor,/01/12/2026,PADARIA,-12,5|VIRGULA|-",
        "Data,Descrição,Valor,/01/12/2026,PADARIA,-12,|VIRGULA|-1200",
        "Data,Descrição,Valor,Documento/01/12/2026,PADARIA,45,1234|PONTO|4500",
        "Data,Descrição,Valor,Documento/01/12/2026,PADARIA,45,12|PONTO|-",
        "Extrato/01/12/2026,PADARIA,-12,5|VIRGULA|-"
    })
    void deveConferirPorOutrosCabecalhos(String linhas, SeparadorDecimal decimal, Long centavos) {
        conferir(linhas, unico(decimal, true), centavos);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "01/12/2026,PADARIA,-12,5|2|VIRGULA|-",
        "01/12/2026,PADARIA,-12,123|2|VIRGULA|-",
        "01/12/2026,MERCADO,1,234.56|2|PONTO|-",
        "01/12/2026,MERCADO,1,234.56|3|PONTO|-",
        "01/12/2026,PADARIA,-12,5|3|VIRGULA|-",
        "01/12/2026,MERCADO,45,1234|2|PONTO|-",
        "01/12/2026,LOJA RUA X, 45,-12.50|2|PONTO|-",
        "01/12/2026,FEIRA,3.00/01/12/2026,PIX,4.00/01/12/2026,LOJA, 45.00,-12.50|2|PONTO|-",
        "01/12/2026,FEIRA,3,00/01/12/2026,PIX,4,00/01/12/2026,LUZ,30|2|VIRGULA|-",
        "01/12/2026,FEIRA,3.00/01/12/2026,PIX,4.00/01/12/2026,LUZ,30|2|PONTO|3000",
        "01/12/2026,PADARIA,-12.50,900.00|2|PONTO|-1250",
        "01/12/2026,PADARIA,1001,12.50|3|PONTO|1250",
        "01/12/2026,PIX,1001,123.45|3|PONTO|12345",
        "01/12/2026,PIX,101,123.45|3|PONTO|-"
    })
    void deveConferirSemCabecalho(String linhas, int coluna, SeparadorDecimal decimal, Long centavos) {
        conferir(linhas, new Layout(Separador.VIRGULA, decimal, false, 0, 1, coluna, null, null, false), centavos);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "true|01/12/2026,PADARIA,12,5,|-",
        "true|01/12/2026,PADARIA,12.50,,|-",
        "true|01/12/2026,PADARIA,0,50,|-",
        "true|01/12/2026,PADARIA,,12,5|-",
        "true|01/12/2026,PADARIA,12,50|-",
        "true|01/12/2026,LOJA,0,12.50,|-",
        "true|01/12/2026,PADARIA,12.50,|-1250",
        "true|01/12/2026,PADARIA,,12.50|1250",
        "true|01/12/2026,PADARIA,0,1500|150000",
        "false|01/12/2026,PADARIA,12,5,|-",
        "false|01/12/2026,PADARIA,0,5,|-",
        "false|01/12/2026,PADARIA,,1,234.56|-",
        "false|01/12/2026,PADARIA,12.50,|-1250"
    })
    void deveConferirDebitoECredito(boolean cabecalho, String linhas, Long centavos) {
        conferir((cabecalho ? "Data,Descrição,Débito,Crédito/" : "") + linhas,
                new Layout(Separador.VIRGULA, SeparadorDecimal.PONTO, cabecalho, 0, 1, null, 2, 3, false), centavos);
    }

    /** Linhas aceitas em que o valor pode estar partido. O "aviso" faz a tela trazê-las desmarcadas. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Valor,Saldo|01/12/2026,PADARIA,-12,5|true",
        "Valor,Saldo|01/12/2026,MERCADO,1,234.56|true",
        "Valor,Saldo|01/12/2026,LOJA RUA X, 45,-12.50|true",
        "Valor,Saldo|01/12/2026,PADARIA,-12,|false",
        "Valor,Saldo|01/12/2026,PADARIA,-12.50,900.00|false",
        "Valor,Saldo|01/12/2026,PADARIA,-12,ok|false",
        "Débito,Crédito|01/12/2026,PADARIA,0,5|true",
        "Débito,Crédito|01/12/2026,PADARIA,12.50,|false",
        "Débito,Crédito|01/12/2026,PADARIA,,45|false"
    })
    void deveAvisarQuandoOValorEAmbiguo(String colunas, String linha, boolean avisa) {
        boolean par = colunas.startsWith("Débito");
        LinhaLida lida = ler(List.of("Data,Descrição," + colunas, linha), new Layout(Separador.VIRGULA,
                SeparadorDecimal.PONTO, true, 0, 1, par ? null : 2, par ? 2 : null, par ? 3 : null, false)).getFirst();

        assertThat(lida.valida()).isTrue();
        assertThat(lida.aviso()).isEqualTo(avisa ? InterpretadorDeLinhas.VALOR_AMBIGUO : null);
    }

    /** O rodapé já é ERRO por faltar coluna. Ele não torna suspeitas as linhas completas. */
    @Test
    void deveIgnorarORodapeAoCompararAsLinhas() {
        List<LinhaLida> linhas = ler(List.of("Data,Descrição,Valor,Documento", "01/12/2026,PADARIA,45,1234",
                "Total,900.00"), unico(SeparadorDecimal.PONTO, true));

        assertThat(linhas).extracting(LinhaLida::valorCentavos).containsExactly(4500L, null);
    }

    /** A data depois de um valor inteiro não é o resto dele. */
    @Test
    void deveAceitarInteiroAntesDaData() {
        conferir("-12,01/12/2026,PADARIA",
                new Layout(Separador.VIRGULA, SeparadorDecimal.PONTO, false, 1, 2, 0, null, null, false), -1200L);
    }

    /** O decimal com vírgula não parte campos aqui: nenhuma linha pode virar erro por causa das regras acima. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "true|01/12/2026;PADARIA;45;12;;;", "true|01/12/2026;PADARIA;45;1234", "false|01/12/2026;PADARIA;45;12",
        "false|01/12/2026;FEIRA;1,00/01/12/2026;FEIRA;1,00/01/12/2026;PADARIA;45;1234;x"
    })
    void naoDeveMudarOPontoEVirgula(boolean cabecalho, String linhas) {
        conferir((cabecalho ? "Data;Descrição;Valor;Documento/" : "") + linhas, new Layout(Separador.PONTO_E_VIRGULA,
                SeparadorDecimal.VIRGULA, cabecalho, 0, 1, 2, null, null, false), 4500L);
    }

    private enum Formato {
        VIRGULA_DUAS_CASAS, VIRGULA_SEM_ZERO, MILHAR_BRASILEIRO, MILHAR_AMERICANO, COM_REAL, SINAL_NO_FIM,
        // Estes dois não se partem: provam que as linhas certas continuam aceitas.
        COM_PONTO, ENTRE_ASPAS;

        String escrever(long centavos) {
            String sinal = centavos < 0 ? "-" : "";
            long reais = Math.abs(centavos) / 100;
            String casas = String.format("%02d", Math.abs(centavos) % 100);
            String americano = String.format(Locale.US, "%,d", reais);
            String brasileiro = americano.replace(',', '.');
            return switch (this) {
                case VIRGULA_DUAS_CASAS -> sinal + reais + "," + casas;
                case VIRGULA_SEM_ZERO -> sinal + reais + "," + casas.replaceAll("0$", "");
                case MILHAR_BRASILEIRO -> sinal + brasileiro + "," + casas;
                case MILHAR_AMERICANO -> sinal + americano + "." + casas;
                case COM_REAL -> sinal + "R$ " + brasileiro + "," + casas;
                case SINAL_NO_FIM -> reais + "," + casas + sinal;
                case COM_PONTO -> sinal + reais + "." + casas;
                case ENTRE_ASPAS -> "\"" + sinal + brasileiro + "," + casas + "\"";
            };
        }
    }

    private enum Tipo { VALOR, DEBITO, CREDITO }

    /** O cabeçalho (vazio se não houver), a linha com "?" no lugar do valor e o que esse valor é. */
    private record Modelo(String cabecalho, String linha, int descricao, int valor, Tipo tipo) {

        Layout layout(SeparadorDecimal decimal) {
            boolean unico = tipo == Tipo.VALOR;
            return new Layout(Separador.VIRGULA, decimal, !cabecalho.isEmpty(), 0, descricao, unico ? valor : null,
                    unico ? null : 2, unico ? null : 3, false);
        }

        /** No par, o sinal vem da coluna. */
        long esperado(long centavos) {
            return switch (tipo) {
                case VALOR -> centavos;
                case DEBITO -> -Math.abs(centavos);
                case CREDITO -> Math.abs(centavos);
            };
        }
    }

    private static final List<Modelo> MODELOS = List.of(
            new Modelo("Data,Descrição,Valor", "01/12/2026,FEIRA,?", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor", "01/12/2026,FEIRA,?,", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor", "01/12/2026,LOJA RUA X, 45,?", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor,", "01/12/2026,FEIRA,?,", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor,Saldo", "01/12/2026,FEIRA,?,", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor,Saldo", "01/12/2026,FEIRA,?", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor,Saldo", "01/12/2026,FEIRA,?,900.00", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor,Saldo", "01/12/2026,FEIRA,?,900.00,", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor,Saldo", "01/12/2026,LOJA RUA X, 45,?,", 1, 2, Tipo.VALOR),
            new Modelo("Data,Descrição,Valor,Saldo", "01/12/2026,LOJA RUA X, 45,?", 1, 2, Tipo.VALOR),
            new Modelo("Data,Valor,Descrição", "01/12/2026,?,FEIRA", 2, 1, Tipo.VALOR),
            new Modelo("Data,Descrição,Saldo,Valor", "01/12/2026,FEIRA,900,?", 1, 3, Tipo.VALOR),
            new Modelo("Data,Descrição,Débito,Crédito", "01/12/2026,FEIRA,?,", 1, 2, Tipo.DEBITO),
            new Modelo("Data,Descrição,Débito,Crédito", "01/12/2026,FEIRA,?", 1, 2, Tipo.DEBITO),
            new Modelo("Data,Descrição,Débito,Crédito", "01/12/2026,FEIRA,,?", 1, 3, Tipo.CREDITO),
            new Modelo("", "01/12/2026,FEIRA,?", 1, 2, Tipo.VALOR),
            new Modelo("", "01/12/2026,FEIRA,?,", 1, 2, Tipo.VALOR),
            new Modelo("", "01/12/2026,FEIRA,?,900.00", 1, 2, Tipo.VALOR),
            new Modelo("", "01/12/2026,LOJA RUA X, 45,?", 1, 2, Tipo.VALOR),
            new Modelo("", "01/12/2026,FEIRA,?,", 1, 2, Tipo.DEBITO),
            new Modelo("", "01/12/2026,FEIRA,,?", 1, 3, Tipo.CREDITO));

    /** Cada valor sozinho no arquivo e também todos juntos, com valores redondos sem vírgula no meio. */
    @ParameterizedTest
    @EnumSource(SeparadorDecimal.class)
    void nuncaDeveGravarOutroValorSemAviso(SeparadorDecimal decimal) {
        Random sorteio = new Random(20261227);
        List<Long> valores = new ArrayList<>(List.of(1L, 5L, 50L, 100L, 1_250L, -1_250L, 123_456L, -123_456_789L));
        for (int i = 0; i < 100; i++) {
            long limite = (long) Math.pow(10, 2 + sorteio.nextInt(8));
            valores.add((1 + sorteio.nextLong(limite)) * (sorteio.nextBoolean() ? 1 : -1));
        }
        int aceitas = 0;
        for (Modelo modelo : MODELOS) {
            for (Formato formato : Formato.values()) {
                List<Long> originais = new ArrayList<>();
                List<String> linhas = new ArrayList<>();
                for (long valor : valores) {
                    String escrito = formato.escrever(valor);
                    if (escrito.endsWith(",")) {
                        continue;
                    }
                    originais.add(valor);
                    linhas.add(modelo.linha().replace("?", escrito));
                    aceitas += aceitasSemAviso(modelo, decimal, List.of(valor), List.of(linhas.getLast()));
                    if (originais.size() % 3 == 0) {
                        originais.add(3_000L);
                        linhas.add(modelo.linha().replace("?", "30"));
                    }
                }
                aceitas += aceitasSemAviso(modelo, decimal, originais, linhas);
            }
        }
        assertThat(aceitas).isGreaterThan(6_000);
    }

    /** Confere as linhas aceitas sem aviso e devolve quantas foram. */
    private static int aceitasSemAviso(Modelo modelo, SeparadorDecimal decimal, List<Long> originais,
            List<String> linhas) {
        List<LinhaLida> lidas = ler(modelo.cabecalho().isEmpty() ? linhas
                : Stream.concat(Stream.of(modelo.cabecalho()), linhas.stream()).toList(), modelo.layout(decimal));
        assertThat(lidas).hasSize(originais.size());
        int aceitas = 0;
        for (int i = 0; i < lidas.size(); i++) {
            LinhaLida lida = lidas.get(i);
            if (lida.valida() && lida.aviso() == null) {
                aceitas++;
                assertThat(lida.valorCentavos()).as("%s em %s", linhas.get(i), modelo)
                        .isEqualTo(modelo.esperado(originais.get(i)));
            }
        }
        return aceitas;
    }

    private static void conferir(String linhas, Layout layout, Long centavos) {
        // A barra das datas fica entre dígitos; a que separa linhas vem antes de uma data inteira.
        LinhaLida ultima = ler(List.of(linhas.split("/(?=[0-9]{2}/[0-9]{2}/)")), layout).getLast();

        assertThat(ultima.valida()).as(ultima.toString()).isEqualTo(centavos != null);
        assertThat(ultima.valorCentavos()).isEqualTo(centavos);
    }

    private static List<LinhaLida> ler(List<String> linhas, Layout layout) {
        return LeitorDeExtrato.ler(String.join("\n", linhas).getBytes(StandardCharsets.UTF_8), layout);
    }

    private static Layout unico(SeparadorDecimal decimal, boolean temCabecalho) {
        return new Layout(Separador.VIRGULA, decimal, temCabecalho, 0, 1, 2, null, null, false);
    }
}
