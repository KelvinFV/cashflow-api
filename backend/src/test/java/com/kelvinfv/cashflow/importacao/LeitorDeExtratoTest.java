package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class LeitorDeExtratoTest {

    private static final Layout VALOR_UNICO = layout(2, null, null, false);
    private static final Layout DEBITO_E_CREDITO = layout(null, 2, 3, false);

    @ParameterizedTest
    @ValueSource(strings = {"UTF-8", "ISO-8859-1", "windows-1252"})
    void deveReconhecerACodificacao(String charset) {
        byte[] arquivo = "01/12/2026;Pão de açúcar;-1,00".getBytes(Charset.forName(charset));

        assertThat(LeitorDeExtrato.ler(arquivo, VALOR_UNICO))
                .containsExactly(new LinhaLida(1, LocalDate.of(2026, 12, 1), "Pão de açúcar", -100L, null));
    }

    @Test
    void deveIgnorarOBom() {
        assertThat(ler("\uFEFF01/12/2026;Feira;1,00", VALOR_UNICO)).allMatch(LinhaLida::valida);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "31/02/2026;Feira;1,00|A data é inválida. Use dd/mm/aaaa ou aaaa-mm-dd.",
        "31/12/1899;Feira;1,00|A data precisa ficar entre 1900 e 2999.",
        "01/01/3000;Feira;1,00|A data precisa ficar entre 1900 e 2999.",
        "01/12/2026; ;1,00|A descrição está vazia.",
        "01/12/2026;\u0301;1,00|A descrição está vazia.",
        "01/12/2026;Fei\u0007ra;1,00|A descrição contém caracteres inválidos.",
        "01/12/2026;Feira;|O valor está vazio.",
        "01/12/2026;Feira;0,00|O valor não pode ser zero.",
        "01/12/2026;Feira;1,005|O valor é inválido. Confira o separador decimal; são aceitas até duas casas.",
        "01/12/2026;Feira;10.000.000.000,01|O valor não pode passar de R$ 10 bilhões.",
        "01/12/2026;Feira|A linha tem menos colunas que o esperado."
    })
    void deveExplicarOErroSemDerrubarOArquivo(String linha, String motivo) {
        // O texto de apoio dilui o caractere de controle, que em um arquivo minúsculo pareceria binário.
        List<LinhaLida> linhas = ler(linha + "\n02/12/2026;" + "x".repeat(200) + ";2,00", VALOR_UNICO);

        assertThat(linhas).extracting(LinhaLida::motivo).containsExactly(motivo, null);
    }

    @Test
    void deveAceitarDescricaoDe255CaracteresERecusarDe256() {
        assertThat(ler("01/12/2026;" + "x".repeat(255) + ";1,00", VALOR_UNICO).getFirst().valida()).isTrue();
        assertThat(ler("01/12/2026;" + "x".repeat(256) + ";1,00", VALOR_UNICO).getFirst().motivo())
                .isEqualTo("A descrição passa de 255 caracteres.");
    }

    @Test
    void deveJuntarEmUmaLinhaADescricaoComQuebra() {
        assertThat(ler("01/12/2026;\"Feira\r\nda praça\";1,00", VALOR_UNICO).getFirst().descricao())
                .isEqualTo("Feira da praça");
    }

    @ParameterizedTest
    @CsvSource({"'12,50', '', -1250", "'-12,50', '', -1250", "'', '12,50', 1250",
        "'12,50', '0,00', -1250", "'0,00', '12,50', 1250"})
    void deveUsarOSinalDaColuna(String debito, String credito, long centavos) {
        assertThat(ler("01/12/2026;Feira;" + debito + ";" + credito, DEBITO_E_CREDITO).getFirst().valorCentavos())
                .isEqualTo(centavos);
    }

    @ParameterizedTest
    @CsvSource({"'1,00', '2,00'", "'', ''", "'0,00', '0,00'", "'abc', '1,00'"})
    void deveExigirExatamenteUmEntreDebitoECredito(String debito, String credito) {
        assertThat(ler("01/12/2026;Feira;" + debito + ";" + credito, DEBITO_E_CREDITO).getFirst().valida()).isFalse();
    }

    @Test
    void deveInverterOSinalSoDaColunaUnica() {
        recusado("layout.inverterSinal", "01/12/2026;Feira;1,00;", layout(null, 2, 3, true));
        assertThat(ler("01/12/2026;Feira;1,00", layout(2, null, null, true)).getFirst().valorCentavos()).isEqualTo(-100);
    }

    /** "12,50" sem aspas em um arquivo separado por vírgula viraria 12 reais sem ninguém notar. */
    @Test
    void deveRecusarLinhaComMaisColunasQueOCabecalho() {
        Layout layout = new Layout(Separador.VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1, 2, null, null, false);

        List<LinhaLida> linhas = ler("data,descricao,valor\n2026-12-01,Feira,12,50\n2026-12-01,Feira,\"12,50\",", layout);

        assertThat(linhas).extracting(LinhaLida::numero, LinhaLida::valorCentavos).containsExactly(
                tuple(2, null), tuple(3, 1250L));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void deveAceitarAte5000LinhasDeDados(int cabecalhos) {
        Layout layout = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, cabecalhos == 1, 0, 1, 2, null,
                null, false);
        String cabecalho = "data;descricao;valor\n".repeat(cabecalhos);

        assertThat(ler(cabecalho + "01/12/2026;Feira;1,00\n".repeat(5000), layout)).hasSize(5000);
        recusado("arquivo", cabecalho + "01/12/2026;Feira;1,00\n".repeat(5001), layout);
        if (cabecalhos == 1) {
            String preambulo = "Extrato;Pessoa Fictícia\n".repeat(19);
            assertThat(ler(preambulo + cabecalho + "01/12/2026;Feira;1,00\n".repeat(5000), layout)).hasSize(5000);
            recusado("arquivo", preambulo + cabecalho + "01/12/2026;Feira;1,00\n".repeat(5001), layout);
        }
    }

    /** Um crédito negativo ou um débito com o sinal dos outros trocado pode ser um estorno. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1,00;/2,00;/-3,00;/;4,00|-100/-200/null/400",
        "-1,00;/-2,00;/3,00;|-100/-200/null",
        "-1,00;/2,00;/;3,00|null/null/300",
        "1,00;/;-2,00|-100/null",
        "0,00;5,00/-0,00;5,00/-1,00;|500/500/-100"
    })
    void deveRecusarSinalQueFogeDoPadrao(String valores, String esperados) {
        String arquivo = Stream.of(valores.split("/")).map(par -> "01/12/2026;Feira;" + par)
                .collect(Collectors.joining("\n"));

        assertThat(ler(arquivo, DEBITO_E_CREDITO)).extracting(linha -> String.valueOf(linha.valorCentavos()))
                .containsExactly(esperados.split("/"));
        assertThat(ler(arquivo, DEBITO_E_CREDITO)).allMatch(linha -> linha.valida() == (linha.valorCentavos() != null));
    }

    /** O valor "-12,50" sem aspas chega partido em "-12" e "50". */
    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "01/12/2026,PADARIA,-12,50|2|-|-|-",
        "01/12/2026,PADARIA,-12,50,|2|-|-|-",
        "01/12/2026,PADARIA,1.234,56,900,00|2|-|-|-",
        "01/12/2026,PADARIA,R$ 12, 50|2|-|-|-",
        "01/12/2026,PADARIA,12,50,|-|2|4|-",
        "01/12/2026,PADARIA,,12,50|-|2|3|-",
        "01/12/2026,PADARIA,-12,5|2|-|-|-",
        "01/12/2026,PADARIA,-12,123|2|-|-|-",
        "01/12/2026,PADARIA,\"-12,50\",50|2|-|-|-1250",
        "01/12/2026,PADARIA,-12|2|-|-|-1200"
    })
    void deveRecusarValorPartidoPelaVirgula(String linha, Integer valor, Integer debito, Integer credito, Long centavos) {
        Layout layout = new Layout(Separador.VIRGULA, SeparadorDecimal.VIRGULA, false, 0, 1, valor, debito, credito,
                false);

        assertThat(ler(linha, layout).getFirst().valorCentavos()).isEqualTo(centavos);
        assertThat(ler(linha, layout).getFirst().valida()).isEqualTo(centavos != null);
    }

    /** A vírgula sobrando no cabeçalho criava uma quarta coluna, que escondia os centavos. */
    @Test
    void deveContarAsColunasDoCabecalhoSoAteAUltimaComNome() {
        Layout layout = new Layout(Separador.VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1, 2, null, null, false);

        assertThat(ler("data,descricao,valor,\n01/12/2026,Feira,12,5\n01/12/2026,Feira,12,", layout))
                .extracting(LinhaLida::valorCentavos).containsExactly(null, 1200L);
    }

    @Test
    void devePularOPreambuloAntesDoCabecalho() {
        Layout layout = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1, 2, null, null, false);
        String dados = "Data;Histórico;Valor (R$)\n01/12/2026;Feira;1,00";

        assertThat(ler("Banco Fictício\nData de emissão;01/12/2026;Valor;100,00\n\n" + dados, layout))
                .containsExactly(new LinhaLida(5, LocalDate.of(2026, 12, 1), "Feira", 100L, null));
        // Na linha 20 ainda é achado; na 21, o cabeçalho passa a ser a primeira linha.
        assertThat(ler("Extrato\n".repeat(19) + dados, layout)).hasSize(1);
        assertThat(ler("Extrato\n".repeat(20) + dados, layout)).hasSize(21);
    }

    /** Sem isto, a transação sumiria como se fosse o cabeçalho, sem nenhum aviso. */
    @Test
    void deveRecusarCabecalhoQueEscondeTransacao() {
        Layout layout = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1, 2, null, null, false);

        recusado("layout.temCabecalho", "01/12/2026;Feira;1,00\n02/12/2026;Pix;2,00", layout);
        recusado("layout.temCabecalho", "01/12/2026;Feira;1,00\ndata;descricao;valor\n02/12/2026;Pix;2,00", layout);
        recusado("layout.temCabecalho", "01/12/2026;Feira;-1,00;\n02/12/2026;Pix;2,00;\n02/12/2026;Pix;2,00;",
                new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1, null, 2, 3, false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  \r\n ", "\uFEFF", ";;;", "a\0b", "PK\u0003\u0004\u0001"})
    void deveRecusarArquivoVazioOuBinario(String conteudo) {
        recusado("arquivo", conteudo, VALOR_UNICO);
    }

    @Test
    void deveRecusarArquivoSoComCabecalho() {
        recusado("arquivo", "data;descricao;valor", new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true,
                0, 1, 2, null, null, false));
    }

    @Test
    void deveApontarOCampoDoLayoutIncoerente() {
        String linha = "01/12/2026;Feira;1,00;";
        recusado("layout.colunaValor", linha, layout(null, null, null, false));
        recusado("layout.colunaValor", linha, layout(2, 3, null, false));
        recusado("layout.colunaDebito", linha, layout(null, null, 3, false));
        recusado("layout.colunaCredito", linha, layout(null, 2, null, false));
        recusado("layout.colunaValor", linha, layout(1, null, null, false));
        recusado("layout.colunaValor", linha, layout(4, null, null, false));
        recusado("layout.colunaCredito", linha, layout(null, 2, 9, false));
    }

    private static void recusado(String campo, String conteudo, Layout layout) {
        assertThatThrownBy(() -> ler(conteudo, layout))
                .isInstanceOfSatisfying(CampoInvalidoException.class,
                        erro -> assertThat(erro.getCampo()).isEqualTo(campo));
    }

    private static List<LinhaLida> ler(String conteudo, Layout layout) {
        return LeitorDeExtrato.ler(conteudo.getBytes(StandardCharsets.UTF_8), layout);
    }

    private static Layout layout(Integer valor, Integer debito, Integer credito, boolean inverter) {
        return new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, false, 0, 1, valor, debito, credito,
                inverter);
    }
}
