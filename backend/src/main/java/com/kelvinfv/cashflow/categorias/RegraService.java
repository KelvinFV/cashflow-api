package com.kelvinfv.cashflow.categorias;

import com.kelvinfv.cashflow.auth.UsuarioRepository;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.NaoEncontradoException;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RegraService {

    /** A reaplicação compara cada transação com cada regra: o teto mantém esse custo previsível. */
    static final int MAXIMO_POR_USUARIO = 200;

    private static final int MAXIMO_MS_REAPLICACAO = 10_000;

    private final RegraRepository regras;
    private final CategoriaService categorias;
    private final UsuarioRepository usuarios;
    private final Clock clock;

    public RegraService(RegraRepository regras, CategoriaService categorias, UsuarioRepository usuarios,
            Clock clock) {
        this.regras = regras;
        this.categorias = categorias;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    public List<RegraResponse> listar(Long usuarioId) {
        return regras.listarEmOrdem(usuarioId).stream().map(RegraResponse::de).toList();
    }

    public RegraResponse buscar(Long id, Long usuarioId) {
        return RegraResponse.de(obter(id, usuarioId));
    }

    public AplicadorDeRegras aplicador(Long usuarioId) {
        return new AplicadorDeRegras(regras.listarEmOrdem(usuarioId));
    }

    /** Para gravar um lote: nenhuma categoria das regras pode ser excluída até o fim da transação de quem chama. */
    @Transactional
    public AplicadorDeRegras aplicadorComCategoriasBloqueadas(Long usuarioId) {
        regras.bloquearCategorias(usuarioId);
        return aplicador(usuarioId);
    }

    @Transactional
    public RegraResponse criar(RegraRequest pedido, Long usuarioId) {
        Categoria categoria = categorias.obter(pedido.categoriaId(), usuarioId);
        // Sem o bloqueio, criações simultâneas contariam as mesmas regras e passariam do teto.
        usuarios.bloquearUsuario(usuarioId);
        if (regras.countByUsuarioId(usuarioId) >= MAXIMO_POR_USUARIO) {
            throw new ConflitoException("Você já tem " + MAXIMO_POR_USUARIO
                    + " regras, o máximo permitido. Exclua uma para criar outra.");
        }
        return salvar(new Regra(usuarioId, pedido.texto(), categoria, pedido.prioridade(),
                clock.instant().truncatedTo(ChronoUnit.MICROS)));
    }

    @Transactional
    public RegraResponse alterar(Long id, RegraRequest pedido, Long usuarioId) {
        Regra regra = obter(id, usuarioId);
        Categoria categoria = categorias.obter(pedido.categoriaId(), usuarioId);
        regra.alterar(pedido.texto(), categoria, pedido.prioridade());
        return salvar(regra);
    }

    @Transactional
    public void excluir(Long id, Long usuarioId) {
        if (regras.excluir(id, usuarioId) == 0) {
            throw naoEncontrada();
        }
    }

    /**
     * Transações em que nenhuma regra casa ficam como estão, mesmo que já tenham categoria. Só uma reaplicação
     * por usuário roda de cada vez, e com tempo limitado. As outras escritas que esperam por ela desistem pelo
     * lock_timeout das conexões (application.yml).
     */
    @Transactional
    public ReaplicacaoResponse reaplicar(Long usuarioId) {
        if (!regras.reservarReaplicacao(usuarioId)) {
            throw new ConflitoException("Já existe uma reaplicação de regras em andamento. Aguarde ela terminar.");
        }
        regras.limitarTempo(MAXIMO_MS_REAPLICACAO);
        regras.bloquearCategorias(usuarioId);
        regras.limitarTempo(MAXIMO_MS_REAPLICACAO);
        long analisadas = regras.contarNaoManuais(usuarioId);
        regras.limitarTempo(MAXIMO_MS_REAPLICACAO);
        return new ReaplicacaoResponse(analisadas, regras.reaplicar(usuarioId));
    }

    private Regra obter(Long id, Long usuarioId) {
        return regras.buscar(id, usuarioId).orElseThrow(RegraService::naoEncontrada);
    }

    private RegraResponse salvar(Regra regra) {
        try {
            return RegraResponse.de(regras.saveAndFlush(regra));
        } catch (DataIntegrityViolationException erro) {
            // A categoria foi excluída entre a consulta e a gravação.
            if (Violacoes.da(erro, "fk_regras_categoria")) {
                throw CategoriaService.naoEncontrada();
            }
            throw erro;
        }
    }

    private static NaoEncontradoException naoEncontrada() {
        return new NaoEncontradoException("Regra não encontrada.");
    }
}
