package com.kelvinfv.cashflow.demo;

import java.util.List;

/** Um tipo de gasto do dia a dia: quantas vezes por mês, entre quais valores e em quais lugares, todos fictícios. */
record Compra(String categoria, int vezesMinimo, int vezesMaximo, int minimoCentavos, int maximoCentavos,
        List<String> lugares) {

    static final List<Compra> DO_DIA_A_DIA = List.of(
            new Compra("Mercado", 4, 6, 4_500, 19_000, List.of("Supermercado Três Ipês", "Mercado Boa Colheita",
                    "Hortifruti Folha Verde", "Mercado Boa Colheita Express")),
            new Compra("Alimentação", 8, 11, 1_600, 7_800, List.of("Restaurante Panela de Barro", "Padaria Pão da Vila",
                    "Lanchonete Ponto Doce", "Pizzaria Forno Azul", "Café Grão Mineiro", "Restaurante Sabor do Cais")),
            new Compra("Transporte", 5, 8, 1_100, 3_600, List.of("Corrida Vai Já", "Corrida Vai Já Noturna",
                    "Recarga Bilhete Metropolitano", "Estacionamento Praça Nova")),
            new Compra("Transporte", 1, 2, 11_000, 18_500, List.of("Posto Estrela do Vale", "Posto Rota Sul")),
            new Compra("Saúde", 0, 2, 1_900, 11_000, List.of("Farmácia Bem Cuidar", "Drogaria Aroeira")),
            new Compra("Lazer", 2, 3, 2_800, 11_500, List.of("Cine Lua Cheia", "Livraria Nanquim", "Teatro da Ladeira",
                    "Boliche Pista Dez")),
            new Compra("Compras", 1, 2, 5_900, 26_000, List.of("Loja Casa Clara", "Magazine Jacarandá",
                    "Calçados Passo Leve", "Eletro Faísca")),
            new Compra(null, 1, 3, 1_500, 8_900, List.of("Pix enviado Marcos Teles", "Compra 004518", "Pagamento avulso",
                    "Pix enviado Condo Festa")));
}
