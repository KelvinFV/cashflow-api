package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.categorias.CategoriaService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Só as escritas do cadastro: ou grava o usuário com as categorias padrão, ou nada. */
@Service
public class GravacaoDeUsuario {

    private final UsuarioRepository usuarios;
    private final CategoriaService categorias;

    public GravacaoDeUsuario(UsuarioRepository usuarios, CategoriaService categorias) {
        this.usuarios = usuarios;
        this.categorias = categorias;
    }

    @Transactional
    public void gravar(Usuario usuario) {
        usuarios.saveAndFlush(usuario);
        categorias.criarPadrao(usuario.getId());
    }
}
