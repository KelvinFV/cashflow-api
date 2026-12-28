package com.kelvinfv.cashflow.transacoes;

import com.kelvinfv.cashflow.auth.UsuarioRepository;
import com.kelvinfv.cashflow.categorias.Categoria;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.categorias.RegraService;
import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.FaixaDeDatas;
import com.kelvinfv.cashflow.comum.NaoEncontradoException;
import com.kelvinfv.cashflow.comum.Textos;
import com.kelvinfv.cashflow.comum.Violacoes;
import com.kelvinfv.cashflow.contas.Conta;
import com.kelvinfv.cashflow.contas.ContaRepository;
import com.kelvinfv.cashflow.limites.EspacoDoBanco;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TransacaoService {

    static final int MAXIMO_POR_USUARIO = 10_000;
    static final int MAXIMO_POR_VISITANTE = 650;

    private static final Sort MAIS_RECENTES = Sort.by(Sort.Direction.DESC, "data", "id");

    private final TransacaoRepository transacoes;
    private final ContaRepository contas;
    private final CategoriaService categorias;
    private final RegraService regras;
    private final UsuarioRepository usuarios;
    private final EspacoDoBanco espaco;
    private final Clock clock;

    public TransacaoService(TransacaoRepository transacoes, ContaRepository contas, CategoriaService categorias,
            RegraService regras, UsuarioRepository usuarios, EspacoDoBanco espaco, Clock clock) {
        this.transacoes = transacoes;
        this.contas = contas;
        this.categorias = categorias;
        this.regras = regras;
        this.usuarios = usuarios;
        this.espaco = espaco;
        this.clock = clock;
    }

    public PaginaResponse<TransacaoResponse> listar(TransacaoFiltro filtro, Long usuarioId) {
        validar(filtro);
        if (filtro.contaId() != null && !contas.existsByIdAndUsuarioId(filtro.contaId(), usuarioId)) {
            throw contaNaoEncontrada();
        }
        if (filtro.categoriaId() != null) {
            categorias.obter(filtro.categoriaId(), usuarioId);
        }
        PageRequest pagina = PageRequest.of(filtro.pagina(), filtro.tamanho(), MAIS_RECENTES);
        return PaginaResponse.de(transacoes.findAll(filtrar(filtro, usuarioId), pagina).map(TransacaoResponse::de));
    }

    public TransacaoResponse buscar(Long id, Long usuarioId) {
        return transacoes.findByIdAndUsuarioId(id, usuarioId)
                .map(TransacaoResponse::de)
                .orElseThrow(TransacaoService::naoEncontrada);
    }

    @Transactional
    public TransacaoResponse criar(NovaTransacaoRequest pedido, Long usuarioId) {
        validarData("data", pedido.data());
        if (pedido.valorCentavos() == 0) {
            throw new CampoInvalidoException("valorCentavos", "O valor não pode ser zero.");
        }
        Conta conta = contas.findByIdAndUsuarioId(pedido.contaId(), usuarioId)
                .orElseThrow(TransacaoService::contaNaoEncontrada);
        boolean manual = pedido.categoriaId() != null;
        Categoria categoria = manual
                ? categorias.obter(pedido.categoriaId(), usuarioId)
                : regras.aplicador(usuarioId).categoriaPara(pedido.descricao()).orElse(null);
        conferirTeto(1, usuarioId);
        return salvar(new Transacao(usuarioId, conta, pedido.data(), pedido.descricao(), pedido.valorCentavos(),
                categoria, manual, clock.instant().truncatedTo(ChronoUnit.MICROS)));
    }

    /**
     * Não bloqueia nada: um lançamento à mão durante a importação pode passar do teto em algumas unidades, o que é
     * melhor que fazer um esperar pelo outro. O teto protege o espaço do banco e não precisa ser exato.
     */
    public void conferirTeto(int novas, Long usuarioId) {
        if (novas == 0) {
            return;
        }
        int maximo = usuarios.teto(usuarioId, MAXIMO_POR_USUARIO, MAXIMO_POR_VISITANTE);
        if (transacoes.countByUsuarioId(usuarioId) + novas > maximo) {
            throw new ConflitoException("O máximo é de " + Textos.comMilhar(maximo)
                    + " transações por usuário, e ele seria ultrapassado. Exclua algumas para continuar.");
        }
    }

    @Transactional
    public TransacaoResponse editar(Long id, EdicaoTransacaoRequest pedido, Long usuarioId) {
        // Categoria antes da transação, como na exclusão de categoria e de visitante. Ao contrário, daria deadlock.
        if (pedido.categoriaId() != null) {
            categorias.proteger(pedido.categoriaId(), usuarioId);
        }
        Transacao transacao = transacoes.buscarParaEditar(id, usuarioId).orElseThrow(TransacaoService::naoEncontrada);
        if (bytes(pedido.descricao()) > bytes(transacao.getDescricao())) {
            espaco.conferir(usuarios.existsByIdAndVisitanteTrue(usuarioId));
        }
        transacao.descrever(pedido.descricao());
        Long atual = transacao.getCategoria() == null ? null : transacao.getCategoria().getId();
        if (!Objects.equals(atual, pedido.categoriaId())) {
            transacao.categorizarManualmente(pedido.categoriaId() == null
                    ? null : categorias.obter(pedido.categoriaId(), usuarioId));
        }
        return salvar(transacao);
    }

    /** A descrição é gravada também na forma normalizada. */
    private static int bytes(String descricao) {
        return Textos.bytes(descricao) + Textos.bytes(Textos.normalizar(descricao));
    }

    @Transactional
    public void excluir(Long id, Long usuarioId) {
        if (transacoes.excluir(id, usuarioId) == 0) {
            throw naoEncontrada();
        }
    }

    private static void validar(TransacaoFiltro filtro) {
        validarData("de", filtro.de());
        validarData("ate", filtro.ate());
        if (filtro.de() != null && filtro.ate() != null && filtro.de().isAfter(filtro.ate())) {
            throw new CampoInvalidoException("de", "A data inicial não pode ser depois da final.");
        }
        if (filtro.semCategoria() && filtro.categoriaId() != null) {
            throw new CampoInvalidoException("semCategoria", "Use categoriaId ou semCategoria, não os dois.");
        }
    }

    private static void validarData(String campo, LocalDate data) {
        if (data != null && !FaixaDeDatas.dataPermitida(data)) {
            throw new CampoInvalidoException(campo, FaixaDeDatas.DATA_FORA_DA_FAIXA);
        }
    }

    private static Specification<Transacao> filtrar(TransacaoFiltro filtro, Long usuarioId) {
        String texto = filtro.texto() == null ? "" : Textos.normalizar(filtro.texto());
        return (transacao, consulta, cb) -> {
            List<Predicate> condicoes = new ArrayList<>();
            condicoes.add(cb.equal(transacao.get("usuarioId"), usuarioId));
            if (filtro.de() != null) {
                condicoes.add(cb.greaterThanOrEqualTo(transacao.get("data"), filtro.de()));
            }
            if (filtro.ate() != null) {
                condicoes.add(cb.lessThanOrEqualTo(transacao.get("data"), filtro.ate()));
            }
            if (filtro.contaId() != null) {
                condicoes.add(cb.equal(transacao.get("conta").get("id"), filtro.contaId()));
            }
            if (filtro.categoriaId() != null) {
                condicoes.add(cb.equal(transacao.get("categoria").get("id"), filtro.categoriaId()));
            }
            if (filtro.semCategoria()) {
                condicoes.add(cb.isNull(transacao.get("categoria")));
            }
            if (!texto.isEmpty()) {
                // locate, e não like, para % e _ serem texto comum.
                condicoes.add(cb.greaterThan(cb.locate(transacao.get("descricaoNormalizada"), texto), 0));
            }
            return cb.and(condicoes.toArray(Predicate[]::new));
        };
    }

    /** Conta ou categoria excluída por outra requisição entre a consulta e a gravação: quem percebe é a FK. */
    private TransacaoResponse salvar(Transacao transacao) {
        try {
            return TransacaoResponse.de(transacoes.saveAndFlush(transacao));
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "fk_transacoes_conta")) {
                throw contaNaoEncontrada();
            }
            if (Violacoes.da(erro, "fk_transacoes_categoria")) {
                if (transacao.isCategoriaManual()) {
                    throw CategoriaService.naoEncontrada();
                }
                throw regrasMudaram();
            }
            throw erro;
        }
    }

    /** A categoria escolhida por uma regra foi excluída antes da gravação. */
    public static ConflitoException regrasMudaram() {
        return new ConflitoException("As regras mudaram durante a operação. Tente de novo.");
    }

    private static NaoEncontradoException contaNaoEncontrada() {
        return new NaoEncontradoException("Conta não encontrada.");
    }

    private static NaoEncontradoException naoEncontrada() {
        return new NaoEncontradoException("Transação não encontrada.");
    }
}
