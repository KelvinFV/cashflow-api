package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kelvinfv.cashflow.comum.MuitasTentativasException;
import java.time.Clock;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/** Os números do application.yml, com o IP conhecido. */
class ConfiguracaoDosLimitesTest {

    private final ApplicationContextRunner base = new ApplicationContextRunner()
            .withInitializer(contexto -> contexto.getBeanFactory()
                    .setConversionService(ApplicationConversionService.getSharedInstance()))
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(SoOsLimites.class);

    @Test
    void deveDeixarCincoCadastrosPorHoraEmCadaEndereco() {
        comLimites(limites -> {
            Origem casa = new Origem("203.0.113.5", null, false);
            repetir(5, () -> limites.cadastro(casa));
            assertThatThrownBy(() -> limites.cadastro(casa)).isInstanceOf(MuitasTentativasException.class);
        });
    }

    @Test
    void deveDeixarDezVisitasPorHoraEmCadaEnderecoEQuinzeEmCadaRede() {
        comLimites(limites -> {
            Origem casa = new Origem("2001:db8:1:1", "2001:db8:1", false);
            repetir(10, () -> limites.visitante(casa));
            assertThatThrownBy(() -> limites.visitante(casa)).isInstanceOf(MuitasTentativasException.class);

            Origem vizinho = new Origem("2001:db8:1:2", "2001:db8:1", false);
            repetir(5, () -> limites.visitante(vizinho));
            assertThatThrownBy(() -> limites.visitante(vizinho)).isInstanceOf(MuitasTentativasException.class);
            // O global é de 20: sobram 5 para as outras redes.
            Origem rua = new Origem("198.51.100.7", null, false);
            repetir(5, () -> limites.visitante(rua));
            assertThatThrownBy(() -> limites.visitante(rua)).isInstanceOf(MuitasTentativasException.class);
        });
    }

    @Test
    void deveReservarEspacoParaOsVisitantes() {
        base.run(contexto -> {
            assertThat(contexto.getEnvironment().getProperty("cashflow.banco.limite-cadastro")).isEqualTo("300MB");
            assertThat(contexto.getEnvironment().getProperty("cashflow.banco.limite-visitante")).isEqualTo("900MB");
        });
    }

    private void comLimites(Consumer<LimitesDeAcesso> teste) {
        base.run(contexto -> teste.accept(
                new LimitesDeAcesso(contexto.getBean(LimitesProperties.class), Clock.systemUTC())));
    }

    private static void repetir(int vezes, Runnable acao) {
        for (int i = 0; i < vezes; i++) {
            acao.run();
        }
    }

    @Configuration
    @EnableConfigurationProperties(LimitesProperties.class)
    static class SoOsLimites {
    }
}
