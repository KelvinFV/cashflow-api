package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.comum.Textos;
import com.kelvinfv.cashflow.contas.TipoConta;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Inventa um ano de vida financeira até a data de referência. Não usa o relógio nem o banco: a mesma data com a mesma
 * semente dá sempre os mesmos dados. O pagamento da fatura fica de fora, porque contaria os gastos do cartão duas vezes.
 */
class GeradorDeExemplo {

    static final int MESES = 12;

    private static final String CORRENTE = "Banco Aurora";
    private static final String CARTAO = "Cartão Horizonte";

    private static final List<DadosDeExemplo.Regra> REGRAS = List.of(
            new DadosDeExemplo.Regra("mercado", "Mercado", 10),
            new DadosDeExemplo.Regra("hortifruti", "Mercado", 10),
            new DadosDeExemplo.Regra("restaurante", "Alimentação", 20),
            new DadosDeExemplo.Regra("padaria", "Alimentação", 20),
            new DadosDeExemplo.Regra("corrida vai já", "Transporte", 30),
            new DadosDeExemplo.Regra("posto", "Transporte", 30),
            new DadosDeExemplo.Regra("farmácia", "Saúde", 40),
            new DadosDeExemplo.Regra("aluguel", "Moradia", 50),
            new DadosDeExemplo.Regra("salário", "Salário", 60));

    /** No mês da viagem, o saldo fica negativo: o painel precisa ter o que mostrar. */
    private static final int MES_DA_VIAGEM = 5;
    private static final int MES_DO_AUMENTO = 6;

    private final LocalDate hoje;
    private final Random sorteio;
    private final List<DadosDeExemplo.Transacao> transacoes = new ArrayList<>();

    private GeradorDeExemplo(LocalDate hoje, long semente) {
        this.hoje = hoje;
        this.sorteio = new Random(semente);
    }

    static DadosDeExemplo gerar(LocalDate hoje, long semente) {
        return new GeradorDeExemplo(hoje, semente).gerar();
    }

    private DadosDeExemplo gerar() {
        YearMonth atual = YearMonth.from(hoje);
        for (int i = 0; i < MESES; i++) {
            YearMonth mes = atual.minusMonths(MESES - 1L - i);
            receitas(mes, i);
            contasFixas(mes);
            primeirasCompras(mes);
            Compra.DO_DIA_A_DIA.forEach(compra -> comprar(mes, compra));
            if (i == MES_DA_VIAGEM) {
                lancar(mes, 12, "Pousada Maré Mansa", -entre(145_000, 175_000), CARTAO, "Lazer");
                lancar(mes, 13, "Passagens Asa Branca", -entre(120_000, 150_000), CARTAO, "Lazer");
            }
        }
        transacoes.sort(Comparator.comparing(DadosDeExemplo.Transacao::data));
        return new DadosDeExemplo(
                List.of(new DadosDeExemplo.Conta(CORRENTE, TipoConta.CORRENTE),
                        new DadosDeExemplo.Conta(CARTAO, TipoConta.CARTAO)),
                REGRAS, List.copyOf(transacoes),
                OrcamentosDeExemplo.para(transacoes, List.of(atual.minusMonths(1), atual)), metas());
    }

    /** O salário cai no dia 1, para o mês atual começar no azul em qualquer dia de visita. */
    private void receitas(YearMonth mes, int indice) {
        long salario = indice < MES_DO_AUMENTO ? 640_000 : 685_000;
        lancar(mes, 1, "Salário Estúdio Girassol", salario, CORRENTE, "Salário");
        if (mes.getMonth() == Month.NOVEMBER || mes.getMonth() == Month.DECEMBER) {
            lancar(mes, 20, "13º salário Estúdio Girassol", salario / 2, CORRENTE, "Salário");
        }
        if (sorteio.nextInt(3) == 0) {
            lancar(mes, entre(8, 26), "Projeto avulso Ateliê Cobalto", entre(35_000, 95_000), CORRENTE, "Outros");
        }
    }

    private void contasFixas(YearMonth mes) {
        lancar(mes, 5, "Aluguel Imobiliária Porto Alto", -165_000, CORRENTE, "Moradia");
        lancar(mes, 6, "Condomínio Edifício das Acácias", -entre(37_000, 41_000), CORRENTE, "Moradia");
        lancar(mes, 10, "Companhia de Energia Solaris", -entre(12_500, 21_000), CORRENTE, "Moradia");
        lancar(mes, 12, "Água e Saneamento Nascente", -entre(6_800, 9_900), CORRENTE, "Moradia");
        lancar(mes, 15, "Internet Fibra Veloz", -9_990, CORRENTE, "Assinaturas");
        lancar(mes, 8, "Tela Viva Streaming", -3_990, CARTAO, "Assinaturas");
        lancar(mes, 18, "Onda Música Premium", -2_190, CARTAO, "Assinaturas");
        lancar(mes, 7, "Academia Corpo em Dia", -10_990, CARTAO, "Saúde");
        lancar(mes, 9, "Curso de Inglês Horizonte Aberto", -15_900, CARTAO, "Educação");
    }

    /** No dia 1 o mês já tem gasto nas categorias dos orçamentos "atenção" e "estourado". */
    private void primeirasCompras(YearMonth mes) {
        lancar(mes, 1, "Supermercado Três Ipês", -entre(24_000, 38_000), CARTAO, "Mercado");
        lancar(mes, 1, "Restaurante Panela de Barro", -entre(4_200, 7_900), CARTAO, "Alimentação");
    }

    private void comprar(YearMonth mes, Compra compra) {
        int vezes = entre(compra.vezesMinimo(), compra.vezesMaximo());
        for (int i = 0; i < vezes; i++) {
            String lugar = compra.lugares().get(sorteio.nextInt(compra.lugares().size()));
            long valor = -comCentavosComuns(entre(compra.minimoCentavos(), compra.maximoCentavos()));
            // Pix sai da conta corrente. O resto vai quase sempre no cartão.
            String conta = lugar.startsWith("Pix") || sorteio.nextInt(4) == 0 ? CORRENTE : CARTAO;
            lancar(mes, entre(1, mes.lengthOfMonth()), lugar, valor, conta, compra.categoria());
        }
    }

    /** Metade dos preços termina em ,00 ou ,90, como nas lojas. */
    private long comCentavosComuns(int centavos) {
        return switch (sorteio.nextInt(4)) {
            case 0 -> centavos / 100 * 100;
            case 1 -> centavos / 100 * 100 + 90;
            default -> centavos;
        };
    }

    private void lancar(YearMonth mes, int dia, String descricao, long valor, String conta, String categoria) {
        LocalDate data = mes.atDay(dia);
        if (!data.isAfter(hoje)) {
            boolean manual = categoria != null && !algumaRegraCasa(descricao);
            transacoes.add(new DadosDeExemplo.Transacao(data, descricao, valor, conta, categoria, manual));
        }
    }

    private static boolean algumaRegraCasa(String descricao) {
        String normalizada = Textos.normalizar(descricao);
        return REGRAS.stream().anyMatch(regra -> normalizada.contains(Textos.normalizar(regra.texto())));
    }

    private List<DadosDeExemplo.Meta> metas() {
        return List.of(
                new DadosDeExemplo.Meta("Reserva de emergência", 1_800_000, 1_125_000, hoje.plusMonths(10)),
                new DadosDeExemplo.Meta("Viagem para a serra", 420_000, 96_000, hoje.plusMonths(6)),
                new DadosDeExemplo.Meta("Notebook novo", 380_000, 380_000, hoje.plusMonths(2)));
    }

    private int entre(int minimo, int maximo) {
        return sorteio.nextInt(minimo, maximo + 1);
    }
}
