package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.contas.TipoConta;
import java.time.LocalDate;
import java.util.List;

/** Tudo o que um visitante recebe. As contas e as categorias são citadas pelo nome, porque ainda não têm id. */
record DadosDeExemplo(List<Conta> contas, List<Regra> regras, List<Transacao> transacoes, List<Orcamento> orcamentos,
        List<Meta> metas) {

    record Conta(String nome, TipoConta tipo) {
    }

    record Regra(String texto, String categoria, int prioridade) {
    }

    /** Categoria nula é "Sem categoria". Manual é a que nenhuma regra daria. */
    record Transacao(LocalDate data, String descricao, long valorCentavos, String conta, String categoria,
            boolean manual) {
    }

    /** O mês é o primeiro dia dele. */
    record Orcamento(LocalDate mes, String categoria, long limiteCentavos) {
    }

    record Meta(String nome, long alvoCentavos, long guardadoCentavos, LocalDate prazo) {
    }
}
