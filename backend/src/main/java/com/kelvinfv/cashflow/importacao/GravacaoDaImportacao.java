package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.categorias.AplicadorDeRegras;
import com.kelvinfv.cashflow.categorias.RegraService;
import com.kelvinfv.cashflow.comum.Violacoes;
import com.kelvinfv.cashflow.contas.ContaRepository;
import com.kelvinfv.cashflow.contas.ContaService;
import com.kelvinfv.cashflow.transacoes.TransacaoService;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** A parte da confirmação que usa o banco, em uma transação só: ou grava todas as linhas, ou nenhuma. */
@Component
public class GravacaoDaImportacao {

    private final ContaRepository contas;
    private final RegraService regras;
    private final Conferencia conferencia;
    private final ImportacaoRepository importacoes;
    private final TransacaoService transacoes;
    private final Clock clock;

    public GravacaoDaImportacao(ContaRepository contas, RegraService regras, Conferencia conferencia,
            ImportacaoRepository importacoes, TransacaoService transacoes, Clock clock) {
        this.contas = contas;
        this.regras = regras;
        this.conferencia = conferencia;
        this.importacoes = importacoes;
        this.transacoes = transacoes;
        this.clock = clock;
    }

    /**
     * O bloqueio da conta faz esperar outra importação na mesma conta, que depois já encontra estas transações
     * gravadas. A ordem conta, categorias, transações é a mesma das outras operações, para não formar deadlock.
     */
    @Transactional
    public ImportacaoResponse gravar(List<LinhaLida> linhas, Long contaId, Set<Long> ignorar, Long usuarioId) {
        contas.bloquearParaImportar(contaId, usuarioId).orElseThrow(ContaService::naoEncontrada);
        AplicadorDeRegras aplicador = regras.aplicadorComCategoriasBloqueadas(usuarioId);
        List<LinhaConferida> conferidas = conferencia.conferir(linhas, contaId, usuarioId, aplicador);

        List<LinhaConferida> novas = com(Situacao.NOVA, conferidas);
        List<LinhaConferida> escolhidas = novas.stream()
                .filter(nova -> !ignorar.contains((long) nova.linha().numero()))
                .toList();
        // Só depois dos bloqueios, para contar também o que outra importação acabou de gravar.
        transacoes.conferirTeto(escolhidas.size(), usuarioId);
        gravar(escolhidas, contaId, usuarioId);
        return new ImportacaoResponse(escolhidas.size(), com(Situacao.DUPLICADA, conferidas).size(),
                com(Situacao.ERRO, conferidas).size(), novas.size() - escolhidas.size());
    }

    /** Uma categoria criada depois do bloqueio das outras, com uma regra, pode ser excluída antes da gravação. */
    private void gravar(List<LinhaConferida> linhas, Long contaId, Long usuarioId) {
        try {
            importacoes.gravar(linhas, contaId, usuarioId, clock.instant().truncatedTo(ChronoUnit.MICROS));
        } catch (DataIntegrityViolationException erro) {
            if (Violacoes.da(erro, "fk_transacoes_categoria")) {
                throw TransacaoService.regrasMudaram();
            }
            throw erro;
        }
    }

    private static List<LinhaConferida> com(Situacao situacao, List<LinhaConferida> linhas) {
        return linhas.stream().filter(linha -> linha.situacao() == situacao).toList();
    }
}
