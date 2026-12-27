package com.kelvinfv.cashflow.contas;

import java.time.Instant;

public record ContaResponse(Long id, String nome, TipoConta tipo, Instant criadoEm) {

    static ContaResponse de(Conta conta) {
        return new ContaResponse(conta.getId(), conta.getNome(), conta.getTipo(), conta.getCriadoEm());
    }
}
