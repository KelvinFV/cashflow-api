package com.kelvinfv.cashflow.importacao;

import java.util.List;

public record PerfilResponse(Long id, String nome, Layout layout, List<String> cabecalho) {

    static PerfilResponse de(Perfil perfil) {
        return new PerfilResponse(perfil.getId(), perfil.getNome(), perfil.getLayout(), perfil.getCabecalho());
    }
}
