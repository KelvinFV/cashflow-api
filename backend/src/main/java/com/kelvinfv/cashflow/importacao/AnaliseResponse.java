package com.kelvinfv.cashflow.importacao;

import java.util.List;

public record AnaliseResponse(List<String> colunas, List<List<String>> amostra, Layout sugestao, Long perfilId,
        List<String> avisos) {
}
