package com.kelvinfv.cashflow.importacao;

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
public class PerfilService {

    /** A análise compara o arquivo com todos os perfis: o teto mantém esse custo previsível. */
    static final int MAXIMO_POR_USUARIO = 50;

    private final PerfilRepository perfis;
    private final UsuarioRepository usuarios;
    private final Clock clock;

    public PerfilService(PerfilRepository perfis, UsuarioRepository usuarios, Clock clock) {
        this.perfis = perfis;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    public List<PerfilResponse> listar(Long usuarioId) {
        return perfis.findByUsuarioIdOrderByNomeAscIdAsc(usuarioId).stream().map(PerfilResponse::de).toList();
    }

    public PerfilResponse buscar(Long id, Long usuarioId) {
        return PerfilResponse.de(obter(id, usuarioId));
    }

    /** Para a análise comparar com o arquivo depois, sem segurar a conexão. */
    public List<Perfil> salvos(Long usuarioId) {
        return perfis.findByUsuarioIdOrderByNomeAscIdAsc(usuarioId);
    }

    @Transactional
    public PerfilResponse criar(PerfilRequest pedido, Long usuarioId) {
        pedido.conferirCoerencia();
        // Sem o bloqueio, criações simultâneas contariam os mesmos perfis e passariam do teto.
        usuarios.bloquearUsuario(usuarioId);
        if (perfis.countByUsuarioId(usuarioId) >= MAXIMO_POR_USUARIO) {
            throw new ConflitoException("Você já tem " + MAXIMO_POR_USUARIO
                    + " perfis, o máximo permitido. Exclua um para criar outro.");
        }
        return salvar(new Perfil(usuarioId, pedido.nome(), pedido.layout(), pedido.cabecalho(),
                clock.instant().truncatedTo(ChronoUnit.MICROS)));
    }

    @Transactional
    public PerfilResponse alterar(Long id, PerfilRequest pedido, Long usuarioId) {
        Perfil perfil = obter(id, usuarioId);
        pedido.conferirCoerencia();
        perfil.alterar(pedido.nome(), pedido.layout(), pedido.cabecalho());
        return salvar(perfil);
    }

    @Transactional
    public void excluir(Long id, Long usuarioId) {
        if (perfis.excluir(id, usuarioId) == 0) {
            throw naoEncontrado();
        }
    }

    private Perfil obter(Long id, Long usuarioId) {
        return perfis.findByIdAndUsuarioId(id, usuarioId).orElseThrow(PerfilService::naoEncontrado);
    }

    private PerfilResponse salvar(Perfil perfil) {
        try {
            return PerfilResponse.de(perfis.saveAndFlush(perfil));
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "uk_perfis_usuario_nome")) {
                throw new ConflitoException("Você já tem um perfil com este nome.");
            }
            if (Violacoes.da(erro, "fk_perfis_usuario")) {
                throw new InsufficientAuthenticationException("O usuário do token não existe mais");
            }
            throw erro;
        }
    }

    private static NaoEncontradoException naoEncontrado() {
        return new NaoEncontradoException("Perfil não encontrado.");
    }
}
