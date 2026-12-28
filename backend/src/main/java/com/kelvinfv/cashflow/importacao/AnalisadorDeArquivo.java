package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import com.kelvinfv.cashflow.comum.Textos;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Sugere um layout para um arquivo desconhecido. Experimenta cada separador e fica com o que deixa reconhecer mais
 * colunas. Tudo aqui é palpite: a pessoa confere na tela antes da prévia e pode fixar o separador e o cabeçalho.
 */
final class AnalisadorDeArquivo {

    static final int LINHAS_DE_AMOSTRA = 5;

    /** Bastam as primeiras linhas para reconhecer as colunas, mesmo que o cabeçalho seja a última possível. */
    private static final int LINHAS_EXAMINADAS = Tabela.LINHAS_ATE_O_CABECALHO + 50;

    private static final int MAXIMO_POR_CELULA = 255;

    private static final Set<String> TIPOS_DE_LANCAMENTO = Set.of("D", "C", "DEBITO", "CREDITO",
            "DEB", "CRED", "DEBIT", "CREDIT", "DR", "CR", "SAIDA", "ENTRADA", "+", "-");

    private AnalisadorDeArquivo() {
    }

    record Analise(List<String> colunas, List<List<String>> amostra, Layout sugestao, List<String> avisos) {
    }

    static Analise analisar(String texto) {
        return analisar(texto, AnaliseRequest.NADA_FIXADO);
    }

    static Analise analisar(String texto, AnaliseRequest fixado) {
        Palpite escolhido = (fixado.separador() == null ? Stream.of(Separador.values()) : Stream.of(fixado.separador()))
                .map(separador -> Palpite.com(texto, separador, fixado.temCabecalho()))
                .reduce((atual, outro) -> outro.melhorQue(atual) ? outro : atual)
                .orElseThrow();
        // Só acontece se a pessoa fixou o cabeçalho: sem isso, o palpite já teria desistido dele.
        if (escolhido.escondeTransacao()) {
            throw new CampoInvalidoException("temCabecalho", LeitorDeExtrato.CABECALHO_COM_TRANSACAO);
        }
        // Confere no arquivo todo os limites que a importação vai exigir, para o erro aparecer já na análise.
        LeitorDeExtrato.conferirDados(Tabela.separar(
                LeitorDeExtrato.lerRegistros(texto, escolhido.separador), escolhido.temCabecalho));
        return new Analise(escolhido.nomes, escolhido.amostra(), escolhido.layout(), escolhido.avisos());
    }

    private record Palpite(Separador separador, boolean temCabecalho, Tabela tabela, List<String> nomes,
            PalpiteDeColunas colunas) {

        static Palpite com(String texto, Separador separador, Boolean cabecalhoFixado) {
            List<RegistroCsv> registros = LeitorCsv.ler(texto, separador, LINHAS_EXAMINADAS);
            if (cabecalhoFixado != null) {
                return com(registros, separador, cabecalhoFixado);
            }
            Palpite palpite = com(registros, separador, Tabela.pareceTerCabecalho(registros));
            return palpite.escondeTransacao() ? com(registros, separador, false) : palpite;
        }

        private static Palpite com(List<RegistroCsv> registros, Separador separador, boolean temCabecalho) {
            Tabela tabela = Tabela.separar(registros, temCabecalho);
            List<String> nomes = nomes(tabela);
            return new Palpite(separador, temCabecalho, tabela, nomes, new PalpiteDeColunas(nomes, tabela.dados()));
        }

        /** Empate fica com quem já estava: o ponto e vírgula, mais comum nos bancos brasileiros. */
        boolean melhorQue(Palpite outro) {
            if (colunas.confianca() != outro.colunas.confianca()) {
                return colunas.confianca() > outro.colunas.confianca();
            }
            return nomes.size() > outro.nomes.size();
        }

        /** Só dá para saber quando o palpite achou todas as colunas. */
        boolean escondeTransacao() {
            boolean completo = colunas.data != null && colunas.descricao != null
                    && (colunas.valor != null || colunas.debito != null);
            return completo && LeitorDeExtrato.escondeTransacao(tabela, layout());
        }

        Layout layout() {
            return new Layout(separador, decimal(), temCabecalho, colunas.data, colunas.descricao, colunas.valor,
                    colunas.debito, colunas.credito, false);
        }

        List<List<String>> amostra() {
            return tabela.dados().stream().filter(RegistroCsv::valido).limit(LINHAS_DE_AMOSTRA)
                    .map(this::celulas).toList();
        }

        /** O que a importação ainda não entende e a pessoa precisa saber antes de confiar na prévia. */
        List<String> avisos() {
            List<String> avisos = new ArrayList<>();
            for (int coluna = 0; coluna < nomes.size(); coluna++) {
                if (soTemTipoDeLancamento(coluna)) {
                    avisos.add("A coluna \"" + nomes.get(coluna) + "\" diz se o lançamento é débito ou crédito, e esse "
                            + "formato ainda não é aceito. Confira os sinais na prévia: eles podem ficar errados.");
                }
            }
            avisoDaEstrutura().ifPresent(avisos::add);
            return avisos;
        }

        private boolean soTemTipoDeLancamento(int coluna) {
            List<String> preenchidas = tabela.dados().stream().map(registro -> Textos.aparar(registro.campo(coluna)))
                    .filter(campo -> !campo.isEmpty()).toList();
            return !preenchidas.isEmpty()
                    && preenchidas.stream().allMatch(campo -> TIPOS_DE_LANCAMENTO.contains(Textos.normalizar(campo)));
        }

        /** O maior problema que atinge mais da metade das linhas: recusadas pelo valor, pela contagem ou só suspeitas. */
        private Optional<String> avisoDaEstrutura() {
            List<Integer> dinheiro = colunas.colunasDeDinheiro();
            List<Integer> usadas = Stream.concat(Stream.of(colunas.data, colunas.descricao).filter(Objects::nonNull),
                    dinheiro.stream()).toList();
            EstruturaDoArquivo estrutura = new EstruturaDoArquivo(separador, tabela, usadas);
            if (naMaioria(registro -> dinheiro.stream().anyMatch(c -> estrutura.valorPartido(registro, c)))) {
                return Optional.of("Os valores parecem usar vírgula nos centavos sem aspas, e a vírgula também separa as "
                        + "colunas. Esse formato ainda não é aceito: exporte com ponto e vírgula ou com aspas.");
            }
            // Com mais de uma candidata a valor, só avisa se a linha for recusada com qualquer uma delas.
            List<Integer> valores = colunas.debito != null || dinheiro.isEmpty()
                    ? Collections.singletonList(null) : dinheiro;
            if (naMaioria(registro -> valores.stream().allMatch(c -> estrutura.recusa(registro, c)))) {
                return Optional.of("A maioria das linhas tem uma quantidade de colunas diferente da esperada e será "
                        + "recusada na prévia. Confira se falta colocar algum texto ou valor entre aspas.");
            }
            if (naMaioria(registro -> dinheiro.stream().anyMatch(c -> estrutura.valorAmbiguo(registro, c)))) {
                return Optional.of("A maioria dos valores está sem centavos e a coluna ao lado também é um número. "
                        + "Confira na prévia se eles não foram partidos por uma vírgula.");
            }
            return Optional.empty();
        }

        private boolean naMaioria(Predicate<RegistroCsv> condicao) {
            return tabela.dados().stream().filter(RegistroCsv::valido).filter(condicao).count() * 2
                    > tabela.dados().size();
        }

        /** Todas as linhas da amostra têm o mesmo número de células que os nomes das colunas. */
        private List<String> celulas(RegistroCsv registro) {
            List<String> celulas = new ArrayList<>();
            for (int coluna = 0; coluna < nomes.size(); coluna++) {
                celulas.add(cortar(registro.campo(coluna)));
            }
            return celulas;
        }

        /** O formato que lê mais valores. No empate, o costume: arquivo com vírgulas entre colunas usa ponto. */
        private SeparadorDecimal decimal() {
            long comVirgula = valoresLidosCom(SeparadorDecimal.VIRGULA);
            long comPonto = valoresLidosCom(SeparadorDecimal.PONTO);
            if (comVirgula == comPonto) {
                return separador == Separador.VIRGULA ? SeparadorDecimal.PONTO : SeparadorDecimal.VIRGULA;
            }
            return comVirgula > comPonto ? SeparadorDecimal.VIRGULA : SeparadorDecimal.PONTO;
        }

        private long valoresLidosCom(SeparadorDecimal decimal) {
            return valores().filter(campo -> LeitorDeValor.ler(campo, decimal).isPresent()).count();
        }

        private Stream<String> valores() {
            return colunas.colunasDeDinheiro().stream().flatMap(
                    coluna -> tabela.dados().stream().map(registro -> Textos.aparar(registro.campo(coluna))));
        }

        /** Nunca há nome vazio: a tela salva esta lista no perfil, e ela é comparada com a do próximo arquivo. */
        private static List<String> nomes(Tabela tabela) {
            int quantidade = Math.max(tabela.colunasComNome(), LeitorDeExtrato.quantidadeDeColunas(tabela.dados()));
            List<String> nomes = new ArrayList<>();
            for (int coluna = 0; coluna < quantidade; coluna++) {
                String nome = tabela.cabecalho() == null ? "" : limpar(tabela.cabecalho().campo(coluna));
                nomes.add(nome.isEmpty() ? "Coluna " + (coluna + 1) : nome);
            }
            return nomes;
        }

        /** Um nome com quebra de linha não poderia ser salvo no perfil. */
        private static String limpar(String nome) {
            return Textos.aparar(cortar(Textos.aparar(nome)).replaceAll("[\\p{Cc}\\p{Cs}]+", " "));
        }

        private static String cortar(String texto) {
            return texto.length() <= MAXIMO_POR_CELULA ? texto : texto.substring(0, MAXIMO_POR_CELULA);
        }
    }
}
