package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import com.kelvinfv.cashflow.auth.Usuario;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.config.ScheduledTaskHolder;

/** Uma instalação comum, sem a demo. A rota que não existe está em IsolamentoTest. */
class SemPerfilDemoTest extends TesteDeIntegracao {

    @Autowired
    private ConfigurableApplicationContext contexto;

    @Test
    void deveCarregarSoALimpezaDaDemo() {
        assertThat(Arrays.stream(contexto.getBeanDefinitionNames())
                .map(contexto::getType)
                .filter(tipo -> tipo != null
                        && tipo.getPackageName().endsWith(".cashflow.demo")
                        && !tipo.getSimpleName().endsWith("Test")))
                .extracting(tipo -> tipo.getSimpleName().replaceAll("[$].*", ""))
                .containsExactlyInAnyOrder("LimpezaDeVisitantes", "VisitanteRepository");
        assertThat(contexto.getBeansOfType(ScheduledTaskHolder.class)).as("nenhum agendamento").isEmpty();
    }

    @Test
    void deveApagarSoOsVisitantesVencidosAoSubir() {
        Instant antigo = relogio.instant().minus(Duration.ofDays(30));
        usuarios.saveAndFlush(Usuario.visitante(antigo));
        Usuario vigente = usuarios.saveAndFlush(Usuario.visitante(relogio.instant().minus(Duration.ofMinutes(59))));
        Usuario comum = usuarios.saveAndFlush(new Usuario("Ana", "ana@exemplo.test", "hash-ficticio", antigo));

        contexto.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], contexto,
                Duration.ZERO));

        assertThat(usuarios.findAll()).extracting(Usuario::getId)
                .containsExactlyInAnyOrder(vigente.getId(), comum.getId());
    }
}
