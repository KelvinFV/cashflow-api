package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.comum.Textos;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GeradorDeExemploTest {

    private static final int SEMENTES = 50;

    @Test
    void deveRepetirOsDadosComAMesmaDataESemente() {
        LocalDate hoje = LocalDate.of(2031, 3, 10);

        assertThat(GeradorDeExemplo.gerar(hoje, 7)).isEqualTo(GeradorDeExemplo.gerar(hoje, 7))
                .isNotEqualTo(GeradorDeExemplo.gerar(hoje, 8));
    }

    /** O primeiro dia do mês, o último, o ano bissexto e a virada do ano são os que costumam dar errado. */
    @ParameterizedTest
    @ValueSource(strings = {"2031-03-01", "2031-03-02", "2031-03-31", "2028-02-29", "2029-02-28", "2030-12-31",
            "2031-01-01"})
    void deveGerarDozeMesesCoerentesEmQualquerDia(String data) {
        LocalDate hoje = LocalDate.parse(data);
        YearMonth atual = YearMonth.from(hoje);
        for (int semente = 0; semente < SEMENTES; semente++) {
            DadosDeExemplo dados = GeradorDeExemplo.gerar(hoje, semente);

            assertThat(dados.transacoes()).allSatisfy(transacao -> {
                assertThat(transacao.data()).isBetween(atual.minusMonths(11).atDay(1), hoje);
                assertThat(transacao.valorCentavos()).isNotZero();
                assertThat(transacao.categoria() == null || CategoriaService.PADRAO.contains(transacao.categoria()))
                        .isTrue();
                assertThat(dados.contas()).anyMatch(conta -> conta.nome().equals(transacao.conta()));
            });
            assertThat(dados.transacoes()).hasSizeBetween(300, 700).anyMatch(t -> t.categoria() == null);
            assertThat(saldos(dados)).hasSize(12);
            assertThat(saldos(dados).values().stream().filter(saldo -> saldo > 0)).hasSizeGreaterThanOrEqualTo(9);
            for (YearMonth mes : List.of(atual.minusMonths(1), atual)) {
                assertThat(situacoes(dados, mes)).contains("OK", "ATENCAO", "ESTOURADO");
            }
        }
    }

    /** "Reaplicar às transações antigas" não pode mudar nada logo depois de entrar. */
    @Test
    void deveDarATransacaoAMesmaCategoriaQueAsRegrasDariam() {
        DadosDeExemplo dados = GeradorDeExemplo.gerar(LocalDate.of(2031, 3, 10), 1);

        assertThat(dados.transacoes()).allSatisfy(transacao -> {
            List<String> pelasRegras = dados.regras().stream()
                    .filter(regra -> Textos.normalizar(transacao.descricao()).contains(Textos.normalizar(regra.texto())))
                    .map(DadosDeExemplo.Regra::categoria).distinct().toList();
            if (transacao.categoria() == null || transacao.manual()) {
                assertThat(pelasRegras).isEmpty();
            } else {
                assertThat(pelasRegras).containsExactly(transacao.categoria());
            }
        });
    }

    private static Map<YearMonth, Long> saldos(DadosDeExemplo dados) {
        return dados.transacoes().stream().collect(Collectors.groupingBy(t -> YearMonth.from(t.data()),
                Collectors.summingLong(DadosDeExemplo.Transacao::valorCentavos)));
    }

    private static List<String> situacoes(DadosDeExemplo dados, YearMonth mes) {
        return dados.orcamentos().stream().filter(orcamento -> orcamento.mes().equals(mes.atDay(1))).map(orcamento -> {
            long gasto = -dados.transacoes().stream()
                    .filter(t -> orcamento.categoria().equals(t.categoria()) && t.valorCentavos() < 0)
                    .filter(t -> YearMonth.from(t.data()).equals(mes))
                    .mapToLong(DadosDeExemplo.Transacao::valorCentavos).sum();
            assertThat(orcamento.limiteCentavos()).isPositive();
            if (gasto >= orcamento.limiteCentavos()) {
                return "ESTOURADO";
            }
            return gasto * 5 >= orcamento.limiteCentavos() * 4 ? "ATENCAO" : "OK";
        }).toList();
    }
}
