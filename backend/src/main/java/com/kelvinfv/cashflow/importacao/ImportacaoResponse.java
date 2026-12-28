package com.kelvinfv.cashflow.importacao;

public record ImportacaoResponse(int gravadas, int duplicadas, int erros, int ignoradas) {
}
