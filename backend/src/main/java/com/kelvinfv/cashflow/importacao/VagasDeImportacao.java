package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Limita o trabalho simultâneo. Quem não consegue vaga recebe a resposta na hora, sem ocupar uma conexão do banco.
 * As vagas ficam na memória desta instância: com mais de uma, quem ainda impede a duplicação é o bloqueio da conta.
 */
@Component
public class VagasDeImportacao {

    /** Um arquivo de 1 MB ocupa bem mais que isso depois de separado em campos, e o servidor tem 512 MB. */
    static final int MAXIMO_DE_ARQUIVOS = 4;

    private final Semaphore arquivos = new Semaphore(MAXIMO_DE_ARQUIVOS);
    private final Set<Long> importando = ConcurrentHashMap.newKeySet();

    <T> T processarArquivo(Supplier<T> trabalho) {
        if (!arquivos.tryAcquire()) {
            throw new ServicoOcupadoException(
                    "O servidor está ocupado com outros arquivos. Tente de novo em instantes.");
        }
        try {
            return trabalho.get();
        } finally {
            arquivos.release();
        }
    }

    <T> T importar(Long usuarioId, Supplier<T> trabalho) {
        if (!importando.add(usuarioId)) {
            throw new ConflitoException("Você já tem uma importação em andamento. Aguarde ela terminar.");
        }
        try {
            return processarArquivo(trabalho);
        } finally {
            importando.remove(usuarioId);
        }
    }
}
