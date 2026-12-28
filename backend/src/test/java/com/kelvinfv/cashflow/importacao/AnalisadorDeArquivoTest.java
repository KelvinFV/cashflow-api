package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AnalisadorDeArquivoTest {

    private static final Layout AURORA = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0, 1,
            null, 2, 3, false);
    private static final Layout HORIZONTE = new Layout(Separador.VIRGULA, SeparadorDecimal.PONTO, true, 0, 1, 2, null,
            null, false);
    private static final Layout VALOR_UNICO = new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, true, 0,
            1, 2, null, null, false);

    @Test
    void deveReconhecerOsExtratosDeExemplo() throws IOException {
        AnalisadorDeArquivo.Analise aurora = AnalisadorDeArquivo.analisar(exemplo("banco-aurora.csv"));
        AnalisadorDeArquivo.Analise horizonte = AnalisadorDeArquivo.analisar(exemplo("cartao-horizonte.csv"));

        assertThat(aurora.sugestao()).isEqualTo(AURORA);
        assertThat(aurora.colunas()).containsExactly("Data", "Histórico", "Débito", "Crédito");
        assertThat(aurora.amostra()).hasSize(5).first()
                .isEqualTo(List.of("01/11/2026", "Salário Oficina Horizonte", "", "4.850,00"));
        assertThat(horizonte.sugestao()).isEqualTo(HORIZONTE);
        assertThat(horizonte.amostra().getFirst().get(1)).isEqualTo("Restaurante Sabor & Prosa, Centro");
    }

    @Test
    void deveReconhecerPeloConteudoQuandoNaoHaCabecalho() {
        AnalisadorDeArquivo.Analise analise = AnalisadorDeArquivo.analisar(
                "1001;-12,50;Padaria;01/12/2026\n1002;30,00;Feira;02/12/2026");

        assertThat(analise.colunas()).containsExactly("Coluna 1", "Coluna 2", "Coluna 3", "Coluna 4");
        assertThat(analise.sugestao()).isEqualTo(new Layout(Separador.PONTO_E_VIRGULA, SeparadorDecimal.VIRGULA, false,
                3, 2, 1, null, null, false));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Valor;Data Lançamento;Lançamento|1,00;01/12/2026;Feira|1|2|0",
        "Data;Estabelecimento;Portador;Valor (R$)|01/12/2026;Feira;Ana;1,00|0|1|3",
        "Data;Tipo Lançamento;Histórico;Valor original;Valor|01/12/2026;Pix;Feira;2,00;1,00|0|2|4"
    })
    void deveReconhecerNomesComuns(String cabecalho, String linha, int data, int descricao, int valor) {
        Layout sugestao = AnalisadorDeArquivo.analisar(cabecalho + "\n" + linha).sugestao();

        assertThat(List.of(sugestao.colunaData(), sugestao.colunaDescricao(), sugestao.colunaValor()))
                .containsExactly(data, descricao, valor);
    }

    @Test
    void deveDeixarNuloOQueNaoReconhecer() {
        Layout sugestao = AnalisadorDeArquivo.analisar("nome;cidade\nAna;Vila Fictícia").sugestao();

        assertThat(sugestao.colunaData()).isNull();
        assertThat(sugestao.colunaValor()).isNull();
    }

    @Test
    void deveEscolherOPerfilComOMesmoCabecalho() throws IOException {
        String texto = exemplo("banco-aurora.csv");
        Perfil horizonte = perfil("Horizonte", HORIZONTE, "date", "description", "amount");
        Perfil aurora = perfil("Aurora", AURORA, " data", "HISTORICO", "débito", "Credito");

        assertThat(escolher(texto, horizonte, aurora)).contains(aurora);
        assertThat(escolher(texto, horizonte)).isEmpty();
        assertThat(escolher(texto)).isEmpty();
    }

    @Test
    void naoDeveEscolherEntrePerfisQueSoDiferemNoSinal() throws IOException {
        String texto = exemplo("cartao-horizonte.csv");
        Perfil normal = perfil("Conta", HORIZONTE, "date", "description", "amount");
        Perfil invertido = perfil("Cartão", new Layout(Separador.VIRGULA, SeparadorDecimal.PONTO, true, 0, 1, 2, null,
                null, true), "date", "description", "amount");

        assertThat(escolher(texto, normal, invertido)).isEmpty();
        assertThat(escolher(texto, normal, perfil("Igual", HORIZONTE, "date", "description", "amount")))
                .contains(normal);
        assertThat(escolher(texto, invertido)).contains(invertido);
    }

    /** O layout lê todas as linhas, mas a coluna 2 é o saldo neste arquivo, ou as colunas estão em outra ordem. */
    @ParameterizedTest
    @ValueSource(strings = {"Data;Histórico;Saldo;Valor", "Data;Histórico;Valor;Saldo;Agência", "Histórico;Data;Valor;Saldo",
        "Data;Histórico;Valor", "Data;Histórico;Valor;Limite"})
    void naoDeveEscolherPerfilDeOutroCabecalho(String cabecalho) {
        Perfil perfil = perfil("Banco", VALOR_UNICO, "Data", "Histórico", "Valor", "Saldo");
        String linha = "\n01/12/2026;Feira;1,00;900,00";

        assertThat(escolher("Data;Histórico;Valor;Saldo" + linha, perfil)).contains(perfil);
        assertThat(escolher(cabecalho + linha, perfil)).isEmpty();
        assertThat(escolher(linha.strip(), perfil)).isEmpty();
    }

    /** A linha com uma coluna a mais cria a "Coluna 4" na tela, mas o cabeçalho do arquivo é o mesmo. */
    @Test
    void deveIgnorarNaComparacaoAsColunasQueNaoSaoDoCabecalho() {
        Perfil perfil = perfil("Banco", VALOR_UNICO, "Data", "Histórico", "Valor");
        String texto = "Data;Histórico;Valor\n01/12/2026;Feira;1,00;x";

        assertThat(AnalisadorDeArquivo.analisar(texto).colunas()).endsWith("Coluna 4");
        assertThat(escolher(texto, perfil)).contains(perfil);
    }

    @Test
    void naoDeveIdentificarOArquivoPorUmTituloSolto() {
        Perfil perfil = perfil("Banco", VALOR_UNICO, "Extrato");

        assertThat(escolher("Extrato\n01/12/2026;Feira;1,00", perfil)).isEmpty();
    }

    /** Colunas: data, descrição, valor, débito e crédito sugeridos. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", value = {
        "Data;Histórico;Valor Débito;Valor Crédito|01/12/2026;Feira;1,00;|-|2|3",
        "Data;Histórico;Valor Débito (R$);Valor Crédito (R$);Saldo|01/12/2026;Feira;1,00;;9,00|-|2|3",
        "Data;Histórico;Valor (débito/crédito)|01/12/2026;Feira;1,00|2|-|-",
        "Data;Histórico;Saldo|01/12/2026;Feira;9,00|-|-|-",
        "Data;Histórico;Valor do saldo|01/12/2026;Feira;9,00|-|-|-",
        "Data;Histórico;Saldo;Movimento|01/12/2026;Feira;9,00;1,00|3|-|-",
        "Data;Histórico;Movimento;Disponível|01/12/2026;Feira;1,00;9,00|-|-|-",
        "Data;Histórico;Débito|01/12/2026;Feira;1,00|-|-|-",
        "Data;Histórico;Valor;Débito;Crédito|01/12/2026;Feira;1,00;1,00;|-|-|-",
        "01/12/2026;Feira;1,00;9,00|02/12/2026;Pix;2,00;11,00|-|-|-",
        "01/12/2026;Feira;1,00;1001|02/12/2026;Pix;2,00;1002|2|-|-",
        "Data;Histórico;Valor original;Valor pago|01/12/2026;Feira;1,00;2,00|-|-|-",
        "Data;Histórico;Valor original;Valor pago|01/12/2026;Feira;1,00;2|-|-|-",
        "Data;Histórico;Valor (em US$);Valor (em R$)|01/12/2026;Feira;1,00;5,00|3|-|-",
        "Data;Histórico;Valor BRL;Valor EUR|01/12/2026;Feira;5,00;1,00|2|-|-",
        "Data;Histórico;Valor US$;Valor AR$|01/12/2026;Feira;5,00;1,00|-|-|-",
        "Data;Histórico;Valor (R$);Valor total|01/12/2026;Feira;5,00;1,00|-|-|-",
        "Data;Histórico;Valor (R$);Valor pago (R$)|01/12/2026;Feira;5,00;1,00|-|-|-",
        "Data;Histórico;Valor pago;Valor original;Débito;Crédito|01/12/2026;Feira;1,00;1,00;1,00;|-|-|-"
    })
    void deveSugerirOValorSoSemDuvida(String primeira, String segunda, Integer valor, Integer debito, Integer credito) {
        Layout sugestao = AnalisadorDeArquivo.analisar(primeira + "\n" + segunda).sugestao();

        assertThat(Arrays.asList(sugestao.colunaData(), sugestao.colunaDescricao(), sugestao.colunaValor(),
                sugestao.colunaDebito(), sugestao.colunaCredito())).containsExactly(0, 1, valor, debito, credito);
    }

    @Test
    void deveAcharOCabecalhoDepoisDoPreambulo() {
        AnalisadorDeArquivo.Analise analise = AnalisadorDeArquivo.analisar(
                "Período;01/12/2026\nConta;123\nData;;Valor\n01/12/2026;Feira;1,00");

        assertThat(analise.colunas()).containsExactly("Data", "Coluna 2", "Valor");
        assertThat(analise.amostra()).containsExactly(List.of("01/12/2026", "Feira", "1,00"));
        assertThat(analise.sugestao()).isEqualTo(VALOR_UNICO);
    }

    @Test
    void deveRespeitarOQueFoiFixado() {
        String texto = "Data,x;Histórico;Valor\n01/12/2026;Feira;1,00";

        assertThat(fixar(texto, Separador.VIRGULA, null).colunas()).containsExactly("Data", "x;Histórico;Valor");
        AnalisadorDeArquivo.Analise semCabecalho = fixar(texto, null, false);
        assertThat(semCabecalho.sugestao().separador()).isEqualTo(Separador.PONTO_E_VIRGULA);
        assertThat(semCabecalho.sugestao().temCabecalho()).isFalse();
        assertThat(semCabecalho.colunas()).containsExactly("Coluna 1", "Coluna 2", "Coluna 3");
        assertThat(semCabecalho.amostra()).hasSize(2);
        assertThat(fixar(texto, Separador.PONTO_E_VIRGULA, true).sugestao().temCabecalho()).isTrue();
    }

    @Test
    void naoDeveEsconderTransacaoNoCabecalho() {
        String semCabecalho = "01/12/2026;Feira;1,00\n02/12/2026;Pix;2,00";
        String cabecalhoNoMeio = "01/12/2026;Feira;1,00\nData;Histórico;Valor\n02/12/2026;Pix;2,00";

        for (String texto : List.of(semCabecalho, cabecalhoNoMeio)) {
            assertThat(AnalisadorDeArquivo.analisar(texto).sugestao().temCabecalho()).isFalse();
            assertThatThrownBy(() -> fixar(texto, null, true)).isInstanceOfSatisfying(CampoInvalidoException.class,
                    erro -> assertThat(erro.getCampo()).isEqualTo("temCabecalho"));
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Data;Histórico;Valor;D/C|01/12/2026;Feira;1,00;D|A coluna \"D/C\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;Crédito|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;Saída|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;ENTRADA|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;Déb|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;Créd|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;DR|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;cr|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;Debit|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Tipo|01/12/2026;Feira;1,00;Credit|A coluna \"Tipo\" diz se",
        "Data;Histórico;Valor;Sinal|01/12/2026;Feira;1,00;+|A coluna \"Sinal\" diz se",
        "Data;Histórico;Valor;Sinal|01/12/2026;Feira;1,00;-|A coluna \"Sinal\" diz se",
        "Data,Histórico,Valor,Saldo|01/12/2026,Feira,-12,5|A maioria dos valores está sem centavos",
        "Data,Histórico,Valor,Cidade|01/12/2026,Feira,-12.50,São Paulo, SP|A maioria das linhas tem uma quantidade de colunas",
        "Data,Histórico,Débito,Crédito|01/12/2026,Feira,12.50,,|A maioria das linhas tem uma quantidade de colunas",
        "Data,Histórico,Valor|01/12/2026,Feira,-12,5|Os valores parecem usar vírgula",
        "01/12/2026,Feira,1,234.56|02/12/2026,Pix,3,100.00|Os valores parecem usar vírgula",
        "01/12/2026,Feira,-12,50|02/12/2026,Pix,3,00|Os valores parecem usar vírgula nos centavos sem aspas"
    })
    void deveAvisarDoFormatoQueAindaNaoEAceito(String primeira, String segunda, String aviso) {
        assertThat(AnalisadorDeArquivo.analisar(primeira + "\n" + segunda).avisos()).singleElement().asString()
                .startsWith(aviso);
    }

    @Test
    void deveReconhecerOCabecalhoComDoisValores() {
        AnalisadorDeArquivo.Analise analise = AnalisadorDeArquivo.analisar(
                "Extrato;Pessoa Fictícia\nData;Histórico;Valor original;Valor pago\n01/12/2026;Feira;1,00;2,00");

        assertThat(analise.colunas()).containsExactly("Data", "Histórico", "Valor original", "Valor pago");
        assertThat(analise.sugestao().colunaValor()).isNull();
    }

    @Test
    void naoDeveAvisarDaVirgulaSobrandoEmTodasAsLinhas() {
        assertThat(AnalisadorDeArquivo.analisar(
                "Data,Histórico,Valor,Saldo\n01/12/2026,Feira,1.00,9.00,\n02/12/2026,Pix,2.00,7.00,").avisos()).isEmpty();
    }

    @Test
    void naoDeveAvisarNosExtratosDeExemplo() throws IOException {
        assertThat(AnalisadorDeArquivo.analisar(exemplo("banco-aurora.csv")).avisos()).isEmpty();
        assertThat(AnalisadorDeArquivo.analisar(exemplo("cartao-horizonte.csv")).avisos()).isEmpty();
    }

    private static AnalisadorDeArquivo.Analise fixar(String texto, Separador separador, Boolean temCabecalho) {
        return AnalisadorDeArquivo.analisar(texto, new AnaliseRequest(separador, temCabecalho));
    }

    private static Optional<Perfil> escolher(String texto, Perfil... perfis) {
        return EscolhaDePerfil.escolher(AnalisadorDeArquivo.analisar(texto), List.of(perfis));
    }

    private static Perfil perfil(String nome, Layout layout, String... cabecalho) {
        return new Perfil(1L, nome, layout, layout.temCabecalho() ? List.of(cabecalho) : null, Instant.EPOCH);
    }

    private static String exemplo(String nome) throws IOException {
        return TextoDoArquivo.decodificar(Files.readAllBytes(Path.of("..", "samples", nome)));
    }
}
