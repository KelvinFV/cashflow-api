package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Adivinha qual coluna é a data, a descrição e o valor: primeiro pelo nome no cabeçalho e, se não der, pelo conteúdo.
 * Uma coluna sem palpite fica nula, e a pessoa escolhe na tela. Para o valor, qualquer dúvida deixa nulo: sugerir o
 * saldo no lugar dele importaria números errados.
 */
final class PalpiteDeColunas {

    private final NomesDeColuna nomes;
    private final List<RegistroCsv> dados;
    private final Set<Integer> usadas = new HashSet<>();
    private final List<Integer> candidatasAValor;

    final Integer data;
    final Integer descricao;
    final Integer valor;
    final Integer debito;
    final Integer credito;

    PalpiteDeColunas(List<String> nomes, List<RegistroCsv> dados) {
        this.nomes = new NomesDeColuna(nomes);
        this.dados = dados;

        this.data = usar(primeira(this.nomes.data(this::temData), maisFrequente(PalpiteDeColunas::pontosDeData)));
        this.candidatasAValor = candidatasAValor();
        List<Integer> valoresPeloNome = this.nomes.valores(livreE(this::temValor));
        Integer debitoPeloNome = this.nomes.debito(livreE(this::temValor));
        Integer creditoPeloNome = this.nomes.credito(livreE(this::temValor));
        boolean par = debitoPeloNome != null && creditoPeloNome != null;
        // Com o valor e também o par, não dá para saber qual usar.
        boolean duvida = par && !valoresPeloNome.isEmpty();
        this.debito = par && !duvida ? usar(debitoPeloNome) : null;
        this.credito = par && !duvida ? usar(creditoPeloNome) : null;
        this.valor = par ? null : usar(unica(valoresPeloNome.isEmpty() ? candidatasAValor : valoresPeloNome));
        this.descricao = usar(primeira(this.nomes.descricao(livreE(coluna -> true)),
                maisFrequente(PalpiteDeColunas::pontosDeTexto)));
    }

    /** De onde sai o palpite do separador decimal: as colunas escolhidas ou, na dúvida, todas as candidatas. */
    List<Integer> colunasDeDinheiro() {
        List<Integer> escolhidas = Stream.of(valor, debito, credito).filter(Objects::nonNull).toList();
        return escolhidas.isEmpty() ? candidatasAValor : escolhidas;
    }

    /** Quanto o palpite explica do arquivo. Serve para comparar os separadores. */
    int confianca() {
        return (data == null ? 0 : 2) + (colunasDeDinheiro().isEmpty() ? 0 : 2) + (descricao == null ? 0 : 1);
    }

    /** As colunas com centavos ou, se não houver nenhuma, as de números inteiros. */
    private List<Integer> candidatasAValor() {
        List<Integer> comCentavos = colunasEmQueAMaioria(
                campo -> LeitorDeValor.pareceValor(campo) && !LeitorDeValor.semCasasDecimais(campo));
        return comCentavos.isEmpty() ? colunasEmQueAMaioria(LeitorDeValor::pareceValor) : comCentavos;
    }

    private List<Integer> colunasEmQueAMaioria(Predicate<String> condicao) {
        return IntStream.range(0, nomes.quantidade())
                .filter(coluna -> !usadas.contains(coluna) && !nomes.enganaComoValor(coluna))
                .filter(coluna -> {
                    List<String> preenchidos = campos(coluna).filter(campo -> !campo.isEmpty()).toList();
                    return preenchidos.stream().filter(condicao).count() * 2 > preenchidos.size();
                })
                .boxed().toList();
    }

    private static Integer unica(List<Integer> colunas) {
        return colunas.size() == 1 ? colunas.getFirst() : null;
    }

    private IntPredicate livreE(IntPredicate condicao) {
        return coluna -> !usadas.contains(coluna) && condicao.test(coluna);
    }

    /** A coluna livre com mais pontos, se ela tiver ao menos um. No empate, a primeira. */
    private Integer maisFrequente(ToLongFunction<String> pontos) {
        Integer melhor = null;
        long maximo = 0;
        for (int coluna = 0; coluna < nomes.quantidade(); coluna++) {
            long total = usadas.contains(coluna) ? 0 : campos(coluna).mapToLong(pontos).sum();
            if (total > maximo) {
                melhor = coluna;
                maximo = total;
            }
        }
        return melhor;
    }

    private boolean temData(int coluna) {
        return campos(coluna).anyMatch(campo -> LeitorDeData.ler(campo).isPresent());
    }

    /** Uma coluna de débito ou crédito pode estar toda vazia em um arquivo curto. */
    private boolean temValor(int coluna) {
        return campos(coluna).allMatch(String::isEmpty) || campos(coluna).anyMatch(LeitorDeValor::pareceValor);
    }

    private Stream<String> campos(int coluna) {
        return dados.stream().map(registro -> Textos.aparar(registro.campo(coluna)));
    }

    private static long pontosDeData(String campo) {
        return LeitorDeData.ler(campo).isPresent() ? 1 : 0;
    }

    private static long pontosDeTexto(String campo) {
        return Math.min(campo.chars().filter(Character::isLetter).count(), 40);
    }

    private Integer usar(Integer coluna) {
        if (coluna != null) {
            usadas.add(coluna);
        }
        return coluna;
    }

    private static Integer primeira(Integer preferida, Integer reserva) {
        return preferida != null ? preferida : reserva;
    }
}
