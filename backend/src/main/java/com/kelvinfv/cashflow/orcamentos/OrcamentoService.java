package com.kelvinfv.cashflow.orcamentos;

import com.kelvinfv.cashflow.auth.UsuarioRepository;
import com.kelvinfv.cashflow.categorias.Categoria;
import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.NaoEncontradoException;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrcamentoService {

    static final int MAXIMO_POR_USUARIO = 5_000;

    private final OrcamentoRepository orcamentos;
    private final CategoriaService categorias;
    private final UsuarioRepository usuarios;
    private final Clock clock;

    public OrcamentoService(OrcamentoRepository orcamentos, CategoriaService categorias,
            UsuarioRepository usuarios, Clock clock) {
        this.orcamentos = orcamentos;
        this.categorias = categorias;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    /** São sempre duas consultas, uma para os orçamentos e outra para os gastos, não importa quantos existam. */
    public List<OrcamentoResponse> listar(YearMonth mes, Long usuarioId) {
        Map<Long, Long> gastos = gastosPorCategoria(mes, usuarioId);
        return orcamentos.listar(mes.atDay(1), usuarioId).stream()
                .map(orcamento -> comGasto(orcamento, gastos))
                .toList();
    }

    @Transactional
    public OrcamentoResponse criar(OrcamentoRequest pedido, Long usuarioId) {
        Categoria categoria = categorias.obter(pedido.categoriaId(), usuarioId);
        // Sem o bloqueio, criações e cópias simultâneas contariam os mesmos orçamentos e passariam do teto.
        usuarios.bloquearUsuario(usuarioId);
        if (orcamentos.countByUsuarioId(usuarioId) >= MAXIMO_POR_USUARIO) {
            throw new ConflitoException("Você já tem 5.000 orçamentos, o máximo permitido. "
                    + "Exclua um para criar outro.");
        }
        return salvar(new Orcamento(usuarioId, categoria, pedido.mes(), pedido.limiteCentavos(), agora()));
    }

    @Transactional
    public OrcamentoResponse alterar(Long id, LimiteRequest pedido, Long usuarioId) {
        Orcamento orcamento = orcamentos.buscar(id, usuarioId).orElseThrow(OrcamentoService::naoEncontrado);
        orcamento.alterarLimite(pedido.limiteCentavos());
        return salvar(orcamento);
    }

    @Transactional
    public void excluir(Long id, Long usuarioId) {
        if (orcamentos.excluir(id, usuarioId) == 0) {
            throw naoEncontrado();
        }
    }

    /**
     * Ou copia tudo o que falta, ou nada: parar no teto deixaria o mês pela metade, sem dizer o que ficou de fora.
     * A conta vem depois do INSERT, que é quem sabe quantos faltavam, e a exceção o desfaz.
     *
     * <p>A ordem usuário, categorias é a mesma da criação, em que a FK bloqueia a categoria ao gravar. A exclusão de
     * categoria, a importação e a reaplicação nunca bloqueiam o usuário, então não há como formar deadlock. Com as
     * categorias bloqueadas antes, a cópia espera uma exclusão em andamento e já não encontra os orçamentos dela.
     */
    @Transactional
    public CopiaResponse copiar(YearMonth mes, Long usuarioId) {
        usuarios.bloquearUsuario(usuarioId);
        categorias.proteger(usuarioId);
        int copiados = copiarDoMesAnterior(mes, usuarioId);
        if (copiados > 0 && orcamentos.countByUsuarioId(usuarioId) > MAXIMO_POR_USUARIO) {
            throw new ConflitoException("A cópia passaria do máximo de 5.000 orçamentos por usuário, e nada foi "
                    + "copiado. Exclua alguns para continuar.");
        }
        return new CopiaResponse(copiados);
    }

    /** A FK só recusa se uma categoria surgir e sumir no meio, o que o bloqueio do usuário já impede pela API. */
    private int copiarDoMesAnterior(YearMonth mes, Long usuarioId) {
        try {
            return orcamentos.copiar(mes.minusMonths(1).atDay(1), mes.atDay(1), agora(), usuarioId);
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "fk_orcamentos_categoria")) {
                throw new ConflitoException("As categorias mudaram durante a cópia. Tente de novo.");
            }
            throw erro;
        }
    }

    private OrcamentoResponse salvar(Orcamento orcamento) {
        try {
            orcamentos.saveAndFlush(orcamento);
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "uk_orcamentos_usuario_mes_categoria")) {
                throw new ConflitoException("Esta categoria já tem um orçamento neste mês.");
            }
            // A categoria foi excluída entre a consulta e a gravação.
            if (Violacoes.da(erro, "fk_orcamentos_categoria")) {
                throw CategoriaService.naoEncontrada();
            }
            throw erro;
        }
        return comGasto(orcamento, gastosPorCategoria(orcamento.getMes(), orcamento.getUsuarioId()));
    }

    private Map<Long, Long> gastosPorCategoria(YearMonth mes, Long usuarioId) {
        return orcamentos.gastosDoMes(mes.atDay(1), mes.plusMonths(1).atDay(1), usuarioId).stream()
                .collect(Collectors.toMap(GastoDaCategoria::getCategoriaId, GastoDaCategoria::getGastoCentavos));
    }

    private static OrcamentoResponse comGasto(Orcamento orcamento, Map<Long, Long> gastos) {
        return OrcamentoResponse.de(orcamento, gastos.getOrDefault(orcamento.getCategoria().getId(), 0L));
    }

    private Instant agora() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static NaoEncontradoException naoEncontrado() {
        return new NaoEncontradoException("Orçamento não encontrado.");
    }
}
