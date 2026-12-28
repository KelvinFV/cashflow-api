package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.limites.LimitesProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class DemoConfigTest {

    @Test
    void deveAvisarSoQuandoNaoSabeOCabecalhoDoIp(CapturedOutput saida) {
        criar("CF-Connecting-IP");
        assertThat(saida).doesNotContain("CABECALHO_DO_IP");

        for (String vazio : new String[] {null, "", " "}) {
            criar(vazio);
        }
        assertThat(saida.getOut().split("A demo está ligada sem CABECALHO_DO_IP", -1)).hasSize(4);
    }

    private static void criar(String cabecalho) {
        new DemoConfig(new LimitesProperties(cabecalho, null, null, null, null));
    }
}
