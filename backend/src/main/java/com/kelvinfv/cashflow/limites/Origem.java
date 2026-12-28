package com.kelvinfv.cashflow.limites;

/**
 * De onde veio um pedido. Compartilhada é a origem que só mostra o endereço do proxy, igual para todos: limitar por
 * ela deixaria uma pessoa bloquear as outras, então nesse caso só valem os tetos globais.
 *
 * <p>A rede é o /48 de um IPv6, e nula em um IPv4. Uma pessoa recebe um /64, mas empresas, servidores alugados e até
 * algumas casas recebem um /48, com 65 mil deles.
 */
public record Origem(String endereco, String rede, boolean compartilhada) {

    /** Um IPv4, que não tem rede maior para contar. */
    public Origem(String endereco, boolean compartilhada) {
        this(endereco, null, compartilhada);
    }
}
