package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

class OrigemDoPedidoTest {

    private static final String CABECALHO = "CF-Connecting-IP";
    private static final String PROXY = "10.0.0.9";

    @Test
    void naoDeveConfiarEmNenhumCabecalhoPorPadrao() {
        MockHttpServletRequest pedido = pedido("203.0.113.5");
        pedido.addHeader("X-Forwarded-For", "203.0.113.5");

        assertThat(origem("").de(pedido)).isEqualTo(new Origem(PROXY, false));
        assertThat(origem(null).de(pedido)).isEqualTo(new Origem(PROXY, false));
    }

    @ParameterizedTest
    @CsvSource({
            "203.0.113.5,                203.0.113.5,",
            "::ffff:203.0.113.5,         203.0.113.5,",
            "2001:db8:1:2:3:4:5:6,       20010db800010002/64, 20010db80001/48",
            "2001:DB8:1:2::9,            20010db800010002/64, 20010db80001/48",
            "2001:db8:1:3::9,            20010db800010003/64, 20010db80001/48"})
    void deveUsarOCabecalhoConfiadoEAgruparIpv6(String valor, String esperado, String rede) {
        assertThat(origem(CABECALHO).de(pedido(valor))).isEqualTo(new Origem(esperado, rede, false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "203.0.113.5, 198.51.100.7", "exemplo.test", "1.2", "16909060", "999.1.1.1",
            "[::1]", "fe80::1%eth0", "203.0.113.5:80", "::1::"})
    void deveVoltarAoEnderecoDaConexaoQuandoOValorEInvalido(String valor) {
        assertThat(origem(CABECALHO).de(pedido(valor))).isEqualTo(new Origem(PROXY, true));
    }

    @Test
    void deveVoltarAoEnderecoDaConexaoQuandoOCabecalhoFaltaOuSeRepete() {
        MockHttpServletRequest repetido = pedido("203.0.113.5");
        repetido.addHeader(CABECALHO, "203.0.113.5");

        assertThat(origem(CABECALHO).de(repetido)).isEqualTo(new Origem(PROXY, true));
        assertThat(origem("Outro").de(pedido("203.0.113.5"))).isEqualTo(new Origem(PROXY, true));
    }

    private static OrigemDoPedido origem(String cabecalho) {
        return new OrigemDoPedido(new LimitesProperties(cabecalho, null, null, null, null));
    }

    private static MockHttpServletRequest pedido(String valor) {
        MockHttpServletRequest pedido = new MockHttpServletRequest();
        pedido.setRemoteAddr(PROXY);
        pedido.addHeader(CABECALHO, valor);
        return pedido;
    }
}
