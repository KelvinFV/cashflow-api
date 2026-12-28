package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.auth.AuthService;
import com.kelvinfv.cashflow.auth.AutenticacaoResponse;
import com.kelvinfv.cashflow.auth.TokenService;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.auth.UsuarioRepository;
import com.kelvinfv.cashflow.comum.NaoEncontradoException;
import com.kelvinfv.cashflow.comum.RelogioConfig;
import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cria visitantes com dados de exemplo, e os apaga quando pedem para sair.
 *
 * <p>Por que cinquenta cabem entre os 300 MB dos cadastros e os 900 MB dos visitantes (application.yml). Um visitante
 * nasce com cerca de 500 transações e ocupa uns 250 KB. No pior caso, com todos os tetos cheios de letras coreanas, que
 * triplicam de tamanho nas colunas normalizadas, foram medidos 5,1 MB com os índices, ou 256 MB para os cinquenta.
 *
 * <p>O resto é para as linhas apagadas, que o PostgreSQL só reaproveita depois do autovacuum. Até 40 visitantes podem
 * entrar quase juntos, 20 no fim de uma janela do limite e 20 no começo da outra. Com os cadastros já em 300 MB, trocar
 * 40 de uma vez levou o banco a 764 MB, e as trocas seguintes, a 789 MB. Sem a V6, ele não parava de crescer.
 * Ao mudar um destes tetos (MAXIMO_POR_VISITANTE, em cada service), refaça a conta.
 */
@Service
@Profile("demo")
class VisitanteService {

    private final GravacaoDoVisitante gravacao;
    private final LimpezaDeVisitantes limpeza;
    private final VisitanteRepository visitantes;
    private final UsuarioRepository usuarios;
    private final AuthService auth;
    private final Clock clock;
    private final Duration esperaPorVaga;

    VisitanteService(GravacaoDoVisitante gravacao, LimpezaDeVisitantes limpeza, VisitanteRepository visitantes,
            UsuarioRepository usuarios, AuthService auth, TokenService tokens, Clock clock) {
        this.gravacao = gravacao;
        this.limpeza = limpeza;
        this.visitantes = visitantes;
        this.usuarios = usuarios;
        this.auth = auth;
        this.clock = clock;
        // Uma vaga abre quando alguém passa do tempo garantido ou quando o token vence, o que vier antes.
        Duration validade = tokens.getValidade();
        this.esperaPorVaga = validade.compareTo(GravacaoDoVisitante.TEMPO_GARANTIDO) < 0
                ? validade : GravacaoDoVisitante.TEMPO_GARANTIDO;
    }

    /** Limpa a cada entrada porque o servidor grátis dorme e perde a limpeza das 3h. */
    AutenticacaoResponse entrar() {
        limpeza.limparSemFalhar();
        Instant agora = clock.instant().truncatedTo(ChronoUnit.MICROS);
        LocalDate hoje = LocalDate.ofInstant(agora, RelogioConfig.FUSO);
        Usuario visitante = Usuario.visitante(agora);
        try {
            gravacao.gravar(visitante, GeradorDeExemplo.gerar(hoje, ThreadLocalRandom.current().nextLong()));
        } catch (GravacaoDoVisitante.DemoCheiaException erro) {
            throw new ServicoOcupadoException("A demonstração está com o máximo de visitantes. Uma vaga abre em até "
                    + Math.max(1, esperaPorVaga.toMinutes()) + " min: tente de novo mais tarde.");
        } catch (PessimisticLockingFailureException erro) {
            // Esperou demais por outra entrada ou limpeza. O 409 comum falaria de dados que a pessoa ainda não tem.
            throw new ServicoOcupadoException("A demonstração está ocupada agora. Tente de novo em instantes.");
        }
        return auth.autenticar(visitante);
    }

    /** Quem tem cadastro recebe 404, como se a rota não existisse. */
    @Transactional
    public void sair(Long usuarioId) {
        List<Long> visitante = visitantes.bloquear(usuarioId);
        if (visitante.isEmpty()) {
            if (usuarios.existsById(usuarioId)) {
                throw new NaoEncontradoException("Recurso não encontrado.");
            }
            throw new InsufficientAuthenticationException("O visitante do token não existe mais");
        }
        visitantes.excluir(visitante);
    }
}
