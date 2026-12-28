package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.ArrayList;
import java.util.List;

/**
 * Separa o texto em registros e campos, com aspas no padrão RFC 4180: entre aspas, o separador e a quebra de linha
 * são texto, e "" é uma aspa. Aspas no meio de um campo que não começou com elas são texto comum.
 *
 * <p>Aspas sem fechar são erro só da linha em que abriram: a leitura recomeça na linha seguinte. Como a aspa que
 * falta pode só aparecer muito depois, um registro também não pode passar de algumas linhas. Isso impede que um
 * trecho grande do arquivo vire um campo só e mantém o tempo de leitura proporcional ao tamanho do arquivo.
 */
final class LeitorCsv {

    static final String ERRO_DE_ASPAS = "As aspas desta linha não foram fechadas ou estão fora do lugar.";

    static final int MAXIMO_LINHAS_POR_REGISTRO = 10;

    private final String texto;
    private final char separador;
    private int posicao = 0;
    private int linha = 1;

    private LeitorCsv(String texto, char separador) {
        this.texto = texto;
        this.separador = separador;
    }

    /** Lê no máximo a quantidade pedida de registros. Linhas em branco não contam, mas seguem numeradas. */
    static List<RegistroCsv> ler(String texto, Separador separador, int maximo) {
        LeitorCsv leitor = new LeitorCsv(texto, separador.caractere());
        List<RegistroCsv> registros = new ArrayList<>();
        while (!leitor.terminou() && registros.size() < maximo) {
            RegistroCsv registro = leitor.lerRegistro();
            if (!emBranco(registro)) {
                registros.add(registro);
            }
        }
        return registros;
    }

    /** Uma linha só com separadores (";;;"), comum em planilhas, também está em branco. */
    private static boolean emBranco(RegistroCsv registro) {
        return registro.valido() && registro.campos().stream().allMatch(campo -> Textos.aparar(campo).isEmpty());
    }

    private RegistroCsv lerRegistro() {
        int inicio = posicao;
        int primeiraLinha = linha;
        try {
            List<String> campos = new ArrayList<>();
            boolean continua = true;
            while (continua) {
                String campo = atual('"') ? lerCampoComAspas(primeiraLinha) : lerCampoSimples();
                // Nenhum layout usa as colunas além do máximo, então não precisam ocupar memória.
                if (campos.size() < Layout.MAXIMO_COLUNAS) {
                    campos.add(campo);
                }
                continua = atual(separador);
                if (continua) {
                    posicao++;
                }
            }
            pularFimDeLinha();
            return new RegistroCsv(primeiraLinha, campos, null);
        } catch (LinhaInvalidaException erro) {
            posicao = inicio;
            linha = primeiraLinha;
            pularAteOFimDaLinha();
            pularFimDeLinha();
            return new RegistroCsv(primeiraLinha, List.of(), erro.getMessage());
        }
    }

    private String lerCampoSimples() {
        int inicio = posicao;
        while (!fimDeCampo()) {
            posicao++;
        }
        return texto.substring(inicio, posicao);
    }

    private String lerCampoComAspas(int primeiraLinha) {
        posicao++;
        StringBuilder campo = new StringBuilder();
        while (!terminou()) {
            if (fimDeLinha()) {
                pularFimDeLinha();
                campo.append('\n');
                if (linha - primeiraLinha >= MAXIMO_LINHAS_POR_REGISTRO) {
                    break;
                }
            } else if (!atual('"')) {
                campo.append(texto.charAt(posicao++));
            } else if (posicao + 1 < texto.length() && texto.charAt(posicao + 1) == '"') {
                campo.append('"');
                posicao += 2;
            } else {
                posicao++;
                if (!fimDeCampo()) {
                    break;
                }
                return campo.toString();
            }
        }
        throw new LinhaInvalidaException(ERRO_DE_ASPAS);
    }

    private void pularAteOFimDaLinha() {
        while (!terminou() && !fimDeLinha()) {
            posicao++;
        }
    }

    /** CRLF conta como uma quebra só. */
    private void pularFimDeLinha() {
        if (terminou()) {
            return;
        }
        if (atual('\r') && posicao + 1 < texto.length() && texto.charAt(posicao + 1) == '\n') {
            posicao++;
        }
        posicao++;
        linha++;
    }

    private boolean fimDeCampo() {
        return terminou() || atual(separador) || fimDeLinha();
    }

    private boolean fimDeLinha() {
        return atual('\n') || atual('\r');
    }

    private boolean atual(char esperado) {
        return !terminou() && texto.charAt(posicao) == esperado;
    }

    private boolean terminou() {
        return posicao >= texto.length();
    }
}
