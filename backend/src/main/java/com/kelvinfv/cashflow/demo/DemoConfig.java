package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.limites.LimitesProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Só a demo tem tarefa com hora marcada. */
@Configuration
@Profile("demo")
@EnableScheduling
class DemoConfig {

    private static final Logger LOG = LoggerFactory.getLogger(DemoConfig.class);

    DemoConfig(LimitesProperties limites) {
        if (limites.cabecalhoDoIp() == null || limites.cabecalhoDoIp().isBlank()) {
            LOG.warn("A demo está ligada sem CABECALHO_DO_IP. Atrás de um proxy, todos parecem ter o mesmo endereço, e "
                    + "uma pessoa pode esgotar as tentativas das outras (veja .env.example).");
        }
    }
}
