package com.kelvinfv.cashflow.metas;

import com.kelvinfv.cashflow.auth.UsuarioRepository;
import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.FaixaDeDatas;
import com.kelvinfv.cashflow.comum.NaoEncontradoException;
import com.kelvinfv.cashflow.comum.RelogioConfig;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MetaService {

    static final int MAXIMO_POR_USUARIO = 50;

    private final MetaRepository metas;
    private final UsuarioRepository usuarios;
    private final Clock clock;

    public MetaService(MetaRepository metas, UsuarioRepository usuarios, Clock clock) {
        this.metas = metas;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    public List<MetaResponse> listar(Long usuarioId) {
        LocalDate hoje = hoje();
        return metas.listarEmOrdem(usuarioId).stream().map(meta -> MetaResponse.de(meta, hoje)).toList();
    }

    public MetaResponse buscar(Long id, Long usuarioId) {
        return MetaResponse.de(obter(id, usuarioId), hoje());
    }

    @Transactional
    public MetaResponse criar(MetaRequest pedido, Long usuarioId) {
        conferirFaixa(pedido.prazo());
        if (pedido.prazo().isBefore(hoje())) {
            throw new CampoInvalidoException("prazo", "O prazo não pode estar no passado.");
        }
        // Sem o bloqueio, criações simultâneas contariam as mesmas metas e passariam do teto.
        usuarios.bloquearUsuario(usuarioId);
        if (metas.countByUsuarioId(usuarioId) >= MAXIMO_POR_USUARIO) {
            throw new ConflitoException("Você já tem " + MAXIMO_POR_USUARIO
                    + " metas, o máximo permitido. Exclua uma para criar outra.");
        }
        return salvar(new Meta(usuarioId, pedido.nome(), pedido.valorAlvoCentavos(), pedido.valorGuardadoCentavos(),
                pedido.prazo(), clock.instant().truncatedTo(ChronoUnit.MICROS)));
    }

    /** Aceita prazo no passado, para dar para atualizar o valor guardado de uma meta vencida. */
    @Transactional
    public MetaResponse alterar(Long id, MetaRequest pedido, Long usuarioId) {
        Meta meta = obter(id, usuarioId);
        conferirFaixa(pedido.prazo());
        meta.alterar(pedido.nome(), pedido.valorAlvoCentavos(), pedido.valorGuardadoCentavos(), pedido.prazo());
        return salvar(meta);
    }

    @Transactional
    public void excluir(Long id, Long usuarioId) {
        if (metas.excluir(id, usuarioId) == 0) {
            throw naoEncontrada();
        }
    }

    private Meta obter(Long id, Long usuarioId) {
        return metas.findByIdAndUsuarioId(id, usuarioId).orElseThrow(MetaService::naoEncontrada);
    }

    private MetaResponse salvar(Meta meta) {
        try {
            return MetaResponse.de(metas.saveAndFlush(meta), hoje());
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "fk_metas_usuario")) {
                throw new InsufficientAuthenticationException("O usuário do token não existe mais");
            }
            throw erro;
        }
    }

    private static void conferirFaixa(LocalDate prazo) {
        if (!FaixaDeDatas.dataPermitida(prazo)) {
            throw new CampoInvalidoException("prazo", FaixaDeDatas.DATA_FORA_DA_FAIXA);
        }
    }

    private LocalDate hoje() {
        return LocalDate.now(clock.withZone(RelogioConfig.FUSO));
    }

    private static NaoEncontradoException naoEncontrada() {
        return new NaoEncontradoException("Meta não encontrada.");
    }
}
