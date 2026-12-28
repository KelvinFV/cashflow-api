package com.kelvinfv.cashflow.categorias;

import com.kelvinfv.cashflow.auth.UsuarioRepository;
import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import com.kelvinfv.cashflow.comum.ConflitoException;
import com.kelvinfv.cashflow.comum.NaoEncontradoException;
import com.kelvinfv.cashflow.comum.Textos;
import com.kelvinfv.cashflow.comum.Violacoes;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CategoriaService {

    /** A migration V2 criou estas mesmas categorias para os usuários que já existiam. */
    public static final List<String> PADRAO = List.of("Alimentação", "Mercado", "Transporte", "Moradia", "Saúde",
            "Educação", "Lazer", "Compras", "Assinaturas", "Salário", "Outros");

    /** Limita também a cópia de orçamentos, que grava no máximo um por categoria. */
    static final int MAXIMO_POR_USUARIO = 100;

    private static final String SEM_CATEGORIA = Textos.normalizar("Sem categoria");

    private final CategoriaRepository categorias;
    private final UsuarioRepository usuarios;
    private final Clock clock;

    public CategoriaService(CategoriaRepository categorias, UsuarioRepository usuarios, Clock clock) {
        this.categorias = categorias;
        this.usuarios = usuarios;
        this.clock = clock;
    }

    public List<CategoriaResponse> listar(Long usuarioId) {
        return categorias.findByUsuarioIdOrderByNomeAscIdAsc(usuarioId).stream().map(CategoriaResponse::de).toList();
    }

    public CategoriaResponse buscar(Long id, Long usuarioId) {
        return CategoriaResponse.de(obter(id, usuarioId));
    }

    @Transactional
    public void criarPadrao(Long usuarioId) {
        categorias.saveAll(PADRAO.stream().map(nome -> new Categoria(usuarioId, nome, agora())).toList());
    }

    @Transactional
    public CategoriaResponse criar(CategoriaRequest pedido, Long usuarioId) {
        recusarNomeReservado(pedido.nome());
        // Sem o bloqueio, criações simultâneas contariam as mesmas categorias e passariam do teto.
        usuarios.bloquearUsuario(usuarioId);
        if (categorias.countByUsuarioId(usuarioId) >= MAXIMO_POR_USUARIO) {
            throw new ConflitoException("Você já tem " + MAXIMO_POR_USUARIO
                    + " categorias, o máximo permitido. Exclua uma para criar outra.");
        }
        return salvar(new Categoria(usuarioId, pedido.nome(), agora()));
    }

    @Transactional
    public CategoriaResponse alterar(Long id, CategoriaRequest pedido, Long usuarioId) {
        Categoria categoria = obter(id, usuarioId);
        recusarNomeReservado(pedido.nome());
        categoria.renomear(pedido.nome());
        return salvar(categoria);
    }

    /**
     * As regras e os orçamentos da categoria são apagados pelo ON DELETE CASCADE. As transações são desvinculadas
     * antes, porque a FK só zera categoria_id, e não categoria_manual. O bloqueio impede que outra passe a usar a
     * categoria no meio.
     */
    @Transactional
    public void excluir(Long id, Long usuarioId) {
        categorias.bloquearParaExcluir(id, usuarioId).orElseThrow(CategoriaService::naoEncontrada);
        categorias.desvincularTransacoes(id, usuarioId);
        categorias.excluir(id, usuarioId);
    }

    /** Para os outros services: a categoria, ou 404 se não existir ou for de outro usuário. */
    public Categoria obter(Long id, Long usuarioId) {
        return categorias.findByIdAndUsuarioId(id, usuarioId).orElseThrow(CategoriaService::naoEncontrada);
    }

    /** Para os outros services: nenhuma categoria do usuário é excluída até o fim da transação de quem chama. */
    @Transactional
    public void proteger(Long usuarioId) {
        categorias.protegerCategorias(usuarioId);
    }

    /** Como o anterior, para uma categoria só. Se ela não existir, não faz nada. */
    @Transactional
    public void proteger(Long id, Long usuarioId) {
        categorias.protegerCategoria(id, usuarioId);
    }

    public static NaoEncontradoException naoEncontrada() {
        return new NaoEncontradoException("Categoria não encontrada.");
    }

    private CategoriaResponse salvar(Categoria categoria) {
        try {
            return CategoriaResponse.de(categorias.saveAndFlush(categoria));
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "uk_categorias_usuario_nome")) {
                throw new ConflitoException("Você já tem uma categoria com este nome.");
            }
            if (Violacoes.da(erro, "fk_categorias_usuario")) {
                throw new InsufficientAuthenticationException("O usuário do token não existe mais");
            }
            throw erro;
        }
    }

    private static void recusarNomeReservado(String nome) {
        if (Textos.normalizar(nome).equals(SEM_CATEGORIA)) {
            throw new CampoInvalidoException("nome",
                    "\"Sem categoria\" é reservado para as transações que não têm categoria.");
        }
    }

    private Instant agora() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
