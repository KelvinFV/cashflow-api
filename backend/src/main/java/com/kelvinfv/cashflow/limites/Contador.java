package com.kelvinfv.cashflow.limites;

import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Conta tentativas por chave, em janelas que começam na primeira tentativa. Não é seguro para várias threads: quem usa
 * é LimitesDeAcesso, que tem a trava.
 */
class Contador {

    /**
     * Para a memória não crescer sem fim. Acima disto, a chave mais antiga é esquecida: só um ataque com milhares de
     * endereços ganharia tentativas assim, e quem contém esse são as vagas do BCrypt e os tetos globais.
     */
    static final int MAXIMO_DE_CHAVES = 5_000;

    private final Limite limite;

    /** Como a duração é a mesma para todas, a ordem de inserção é também a de vencimento. */
    private final Map<String, Janela> janelas = new LinkedHashMap<>();

    Contador(Limite limite) {
        this.limite = limite;
    }

    /** Quanto falta para a chave poder tentar de novo. Zero se já pode. */
    Duration espera(String chave, Instant agora) {
        removerVencidas(agora);
        Janela janela = janelas.get(chave);
        return janela == null || janela.usadas < limite.maximo() ? Duration.ZERO : Duration.between(agora, janela.fim);
    }

    /** Devolve a janela usada, para a tentativa poder ser descontada dela depois. */
    Janela somar(String chave, Instant agora) {
        Janela janela = janelas.get(chave);
        if (janela == null) {
            if (janelas.size() >= MAXIMO_DE_CHAVES) {
                removerPrimeira();
            }
            janela = new Janela(agora.plus(limite.janela()));
            janelas.put(chave, janela);
        }
        janela.usadas++;
        return janela;
    }

    int chaves() {
        return janelas.size();
    }

    void zerar() {
        janelas.clear();
    }

    private void removerVencidas(Instant agora) {
        Iterator<Janela> maisAntigas = janelas.values().iterator();
        while (maisAntigas.hasNext() && !maisAntigas.next().fim.isAfter(agora)) {
            maisAntigas.remove();
        }
    }

    private void removerPrimeira() {
        Iterator<Janela> maisAntigas = janelas.values().iterator();
        maisAntigas.next();
        maisAntigas.remove();
    }

    static final class Janela {

        private final Instant fim;
        private int usadas;

        private Janela(Instant fim) {
            this.fim = fim;
        }

        void descontar() {
            usadas--;
        }
    }
}
