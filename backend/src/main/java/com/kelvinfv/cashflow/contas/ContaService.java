package com.kelvinfv.cashflow.contas;

import com.kelvinfv.cashflow.auth.UsuarioRepository;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.NaoEncontradoException;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ContaService {

    static final int MAXIMO_POR_USUARIO = 50;
    static final int MAXIMO_POR_VISITANTE = 20;

    private final ContaRepository contas;
    private final UsuarioRepository usuarios;
    private final Clock clock;

    public ContaService(ContaRepository contas, UsuarioRepository usuarios, Clock clock) {
        this.contas = contas;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    public List<ContaResponse> listar(Long usuarioId) {
        return contas.findByUsuarioIdOrderByNomeAscIdAsc(usuarioId).stream().map(ContaResponse::de).toList();
    }

    public ContaResponse buscar(Long id, Long usuarioId) {
        return ContaResponse.de(obter(id, usuarioId));
    }

    @Transactional
    public ContaResponse criar(ContaRequest pedido, Long usuarioId) {
        conferirTeto(usuarioId);
        return salvar(new Conta(usuarioId, pedido.nome(), pedido.tipo(),
                clock.instant().truncatedTo(ChronoUnit.MICROS)));
    }

    @Transactional
    public ContaResponse alterar(Long id, ContaRequest pedido, Long usuarioId) {
        Conta conta = obter(id, usuarioId);
        conta.alterar(pedido.nome(), pedido.tipo());
        return salvar(conta);
    }

    @Transactional
    public void excluir(Long id, Long usuarioId) {
        try {
            if (contas.excluir(id, usuarioId) == 0) {
                throw naoEncontrada();
            }
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "fk_transacoes_conta")) {
                throw new ConflitoException("Esta conta tem transações e não pode ser excluída.");
            }
            throw erro;
        }
    }

    /** O bloqueio impede que criações simultâneas contem as mesmas contas e passem do teto. */
    private void conferirTeto(Long usuarioId) {
        usuarios.bloquearUsuario(usuarioId);
        int maximo = usuarios.teto(usuarioId, MAXIMO_POR_USUARIO, MAXIMO_POR_VISITANTE);
        if (contas.countByUsuarioId(usuarioId) >= maximo) {
            throw new ConflitoException("Você já tem " + maximo
                    + " contas, o máximo permitido. Exclua uma para criar outra.");
        }
    }

    private Conta obter(Long id, Long usuarioId) {
        return contas.findByIdAndUsuarioId(id, usuarioId).orElseThrow(ContaService::naoEncontrada);
    }

    /** As restrições do banco decidem os conflitos, então o resultado é o mesmo com requisições simultâneas. */
    private ContaResponse salvar(Conta conta) {
        try {
            return ContaResponse.de(contas.saveAndFlush(conta));
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "uk_contas_usuario_nome")) {
                throw new ConflitoException("Você já tem uma conta com este nome.");
            }
            if (Violacoes.da(erro, "fk_contas_usuario")) {
                throw new InsufficientAuthenticationException("O usuário do token não existe mais");
            }
            throw erro;
        }
    }

    public static NaoEncontradoException naoEncontrada() {
        return new NaoEncontradoException("Conta não encontrada.");
    }
}
