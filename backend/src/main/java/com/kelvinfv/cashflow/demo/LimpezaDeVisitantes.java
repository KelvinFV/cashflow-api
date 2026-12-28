package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.auth.TokenService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Apaga os visitantes cujo token já venceu: ninguém mais consegue ver aqueles dados. Existe mesmo sem o perfil demo,
 * para quem desligar a demo não ficar com os dados dela. O horário marcado só vale com o perfil (DemoConfig).
 */
@Component
class LimpezaDeVisitantes {

    private static final Logger LOG = LoggerFactory.getLogger(LimpezaDeVisitantes.class);

    /**
     * O token é emitido logo depois da gravação, então vence um pouco depois da conta feita aqui. A folga também
     * espera o fim de um pedido que tenha começado no último segundo.
     */
    static final Duration FOLGA = Duration.ofMinutes(1);

    /** Cada lote é uma transação curta. Uma falha no meio não desfaz os lotes anteriores. */
    static final int TAMANHO_DO_LOTE = 20;

    private final VisitanteRepository visitantes;
    private final TransactionTemplate transacao;
    private final Clock clock;
    private final Duration vida;

    LimpezaDeVisitantes(VisitanteRepository visitantes, PlatformTransactionManager transacoes, TokenService tokens,
            Clock clock) {
        this.visitantes = visitantes;
        this.transacao = new TransactionTemplate(transacoes);
        this.clock = clock;
        this.vida = tokens.getValidade().plus(FOLGA);
    }

    /**
     * Ao subir também, porque o servidor grátis dorme e pode perder o horário. Uma falha aqui só vai para o log: a API
     * continua no ar, e a próxima limpeza tenta de novo.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 3 * * *", zone = "America/Sao_Paulo")
    void limparSemFalhar() {
        try {
            int apagados = limpar();
            if (apagados > 0) {
                LOG.info("Limpeza de visitantes: {} apagados", apagados);
            }
        } catch (RuntimeException erro) {
            LOG.warn("A limpeza de visitantes falhou e será repetida depois", erro);
        }
    }

    /** Quem foi criado antes disto já venceu. */
    Instant inicioDosVigentes() {
        return clock.instant().minus(vida);
    }

    int limpar() {
        Instant limite = inicioDosVigentes();
        int total = 0;
        int apagados;
        do {
            apagados = transacao.execute(status -> {
                List<Long> vencidos = visitantes.bloquearVencidos(limite, TAMANHO_DO_LOTE);
                if (!vencidos.isEmpty()) {
                    visitantes.excluir(vencidos);
                }
                return vencidos.size();
            });
            total += apagados;
        } while (apagados == TAMANHO_DO_LOTE);
        return total;
    }
}
