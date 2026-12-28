package com.kelvinfv.cashflow.auth;

public record UsuarioResponse(Long id, String nome, String email, boolean visitante) {

    static UsuarioResponse de(Usuario usuario) {
        return new UsuarioResponse(usuario.getId(), usuario.getNome(), usuario.getEmail(),
                usuario.isVisitante());
    }
}
