package com.kelvinfv.cashflow.importacao;

import java.util.List;
import java.util.stream.Stream;

/** Lê o arquivo inteiro com um layout. Problemas de uma linha ficam nela; os do arquivo ou do layout o recusam. */
final class LeitorDeExtrato {

    static final int MAXIMO_LINHAS = 5_000;

    static final String CABECALHO_COM_TRANSACAO =
            "Há uma transação na linha do cabeçalho ou acima dela. Desmarque a opção de cabeçalho.";

    private LeitorDeExtrato() {
    }

    static List<LinhaLida> ler(byte[] arquivo, Layout layout) {
        layout.conferirCoerencia();
        List<RegistroCsv> registros = lerRegistros(TextoDoArquivo.decodificar(arquivo), layout.separador());
        Tabela tabela = Tabela.separar(registros, layout.temCabecalho());
        conferirDados(tabela);
        layout.conferirColunasDoArquivo(quantidadeDeColunas(registros));
        if (escondeTransacao(tabela, layout)) {
            throw Layout.invalida("temCabecalho", CABECALHO_COM_TRANSACAO);
        }
        InterpretadorDeLinhas interpretador = new InterpretadorDeLinhas(layout, tabela);
        return tabela.dados().stream().map(interpretador::interpretar).toList();
    }

    /** Para logo depois do limite, sem ler o resto. As linhas do preâmbulo e do cabeçalho não contam como dados. */
    static List<RegistroCsv> lerRegistros(String texto, Separador separador) {
        return LeitorCsv.ler(texto, separador, MAXIMO_LINHAS + Tabela.LINHAS_ATE_O_CABECALHO + 1);
    }

    static void conferirDados(Tabela tabela) {
        if (tabela.dados().isEmpty()) {
            throw new ArquivoInvalidoException("O arquivo não tem linhas de dados.");
        }
        if (tabela.dados().size() > MAXIMO_LINHAS) {
            throw new ArquivoInvalidoException("O arquivo passa de 5.000 linhas. Divida-o em partes menores.");
        }
    }

    static int quantidadeDeColunas(List<RegistroCsv> registros) {
        return registros.stream().mapToInt(registro -> registro.campos().size()).max().orElse(0);
    }

    /** O cabeçalho e as linhas puladas não são importados. Se uma delas for uma transação, ela sumiria sem aviso. */
    static boolean escondeTransacao(Tabela tabela, Layout layout) {
        if (tabela.cabecalho() == null) {
            return false;
        }
        InterpretadorDeLinhas interpretador = new InterpretadorDeLinhas(layout);
        return Stream.concat(tabela.puladas().stream(), Stream.of(tabela.cabecalho()))
                .anyMatch(registro -> interpretador.interpretar(registro).valida());
    }
}
