package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import com.kelvinfv.cashflow.limites.Origem;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Limita o trabalho simultâneo: um arquivo por pessoa, dois por endereço, três por rede IPv6 e quatro no total. As vagas
 * ficam na memória desta instância: com mais de uma, quem ainda impede a duplicação é o bloqueio da conta.
 */
@Component
public class VagasDeImportacao {

    /** Um arquivo de 1 MB ocupa bem mais que isso depois de separado em campos, e o servidor tem 512 MB. */
    static final int MAXIMO_DE_ARQUIVOS = 4;

    /** Para quem criou vários usuários não ocupar todas as vagas. */
    static final int MAXIMO_POR_ORIGEM = 2;

    /** O /48 de um IPv6, que tem milhares de endereços da mesma pessoa. */
    static final int MAXIMO_POR_REDE = 3;

    /** Quem espera ocupa uma thread das trinta, então são poucos. Os outros recebem a recusa na hora. */
    static final int MAXIMO_ESPERANDO = 6;

    /** Para cada pessoa com um arquivo em andamento, se é uma importação. */
    private final Map<Long, Boolean> pessoas = new HashMap<>();
    private final Map<String, Integer> origens = new HashMap<>();
    private final Duration espera;
    private int arquivos;
    private int esperando;

    public VagasDeImportacao() {
        this(Duration.ofSeconds(5));
    }

    VagasDeImportacao(Duration espera) {
        this.espera = espera;
    }

    <T> T importar(Long usuarioId, Origem origem, Supplier<T> trabalho) {
        return comVaga(usuarioId, true, origem, trabalho);
    }

    /** Análise ou prévia. */
    <T> T conferir(Long usuarioId, Origem origem, Supplier<T> trabalho) {
        return comVaga(usuarioId, false, origem, trabalho);
    }

    private <T> T comVaga(Long usuarioId, boolean importacao, Origem origem, Supplier<T> trabalho) {
        ocupar(usuarioId, importacao, origem);
        try {
            return trabalho.get();
        } finally {
            liberar(usuarioId, origem);
        }
    }

    private synchronized void ocupar(Long usuarioId, boolean importacao, Origem origem) {
        esperarAPessoa(usuarioId);
        // Quem está atrás do mesmo proxy parece ter o mesmo endereço, e um não pode ocupar a vaga do outro.
        boolean origemCheia = !origem.compartilhada()
                && (origens.getOrDefault(origem.endereco(), 0) >= MAXIMO_POR_ORIGEM
                        || origens.getOrDefault(origem.rede(), 0) >= MAXIMO_POR_REDE);
        if (arquivos >= MAXIMO_DE_ARQUIVOS || origemCheia) {
            throw new ServicoOcupadoException(
                    "O servidor está ocupado com outros arquivos. Tente de novo em instantes.");
        }
        arquivos++;
        pessoas.put(usuarioId, importacao);
        origens.merge(origem.endereco(), 1, Integer::sum);
        if (origem.rede() != null) {
            origens.merge(origem.rede(), 1, Integer::sum);
        }
    }

    /**
     * A tela cancela a análise ou a prévia ao pedir outra, mas o servidor não fica sabendo e termina a antiga. Por isso
     * a nova espera um pouco. Já uma importação em andamento é recusada na hora: esperar repetiria o trabalho.
     */
    private void esperarAPessoa(Long usuarioId) {
        long fim = System.nanoTime() + espera.toNanos();
        while (pessoas.containsKey(usuarioId)) {
            long resta = fim - System.nanoTime();
            if (pessoas.get(usuarioId)) {
                throw new ConflitoException("Você já tem uma importação em andamento. Aguarde ela terminar.");
            }
            if (resta <= 0 || esperando >= MAXIMO_ESPERANDO || !esperar(resta)) {
                throw new ConflitoException("Você já tem um arquivo em análise. Aguarde ela terminar.");
            }
        }
    }

    /** Solta o monitor enquanto espera. Falso se a thread foi interrompida. */
    private boolean esperar(long nanos) {
        esperando++;
        try {
            TimeUnit.NANOSECONDS.timedWait(this, nanos);
            return true;
        } catch (InterruptedException erro) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            esperando--;
        }
    }

    private synchronized void liberar(Long usuarioId, Origem origem) {
        arquivos--;
        pessoas.remove(usuarioId);
        devolver(origem.endereco());
        if (origem.rede() != null) {
            devolver(origem.rede());
        }
        notifyAll();
    }

    private void devolver(String chave) {
        origens.computeIfPresent(chave, (mesma, usadas) -> usadas == 1 ? null : usadas - 1);
    }
}
