package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.auth.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Ou grava o visitante com todos os dados dele, ou nada. */
@Component
@Profile("demo")
class GravacaoDoVisitante {

    /** A conta do espaço está em VisitanteService. */
    static final int MAXIMO_DE_VISITANTES = 50;

    /**
     * Com a demo cheia, quem chega toma o lugar do mais antigo que já teve pelo menos este tempo. Sem isto, um curioso
     * com vários endereços fecharia a demo para todos por uma hora. Não dá para expulsar os outros em massa: são
     * 20 entradas por janela fixa de 10 minutos, ou até 59 em 20 minutos, e cada um que entra tira só um.
     */
    static final Duration TEMPO_GARANTIDO = Duration.ofMinutes(20);

    private final UsuarioRepository usuarios;
    private final VisitanteRepository visitantes;
    private final LimpezaDeVisitantes limpeza;
    private final Clock clock;

    GravacaoDoVisitante(UsuarioRepository usuarios, VisitanteRepository visitantes, LimpezaDeVisitantes limpeza,
            Clock clock) {
        this.usuarios = usuarios;
        this.visitantes = visitantes;
        this.limpeza = limpeza;
        this.clock = clock;
    }

    /**
     * A conta do teto vem no fim, já incluindo este visitante, e sob um bloqueio que só o COMMIT solta. Assim nenhuma
     * criação simultânea escapa da conta, e uma só espera pela outra durante a contagem, e não durante a gravação.
     */
    @Transactional
    public void gravar(Usuario visitante, DadosDeExemplo dados) {
        usuarios.saveAndFlush(visitante);
        visitantes.gravar(dados, visitante.getId(), visitante.getCriadoEm());
        visitantes.bloquearTeto();
        Instant vigentes = limpeza.inicioDosVigentes();
        if (visitantes.contarVigentes(vigentes) > MAXIMO_DE_VISITANTES) {
            List<Long> maisAntigo = visitantes.bloquearMaisAntigo(vigentes, clock.instant().minus(TEMPO_GARANTIDO));
            if (maisAntigo.isEmpty()) {
                throw new DemoCheiaException();
            }
            visitantes.excluir(maisAntigo);
        }
    }

    /** Vale também para quem perde uma corrida: a transação inteira é desfeita. */
    static class DemoCheiaException extends RuntimeException {
    }
}
