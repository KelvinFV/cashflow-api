package com.kelvinfv.cashflow.comum;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RelogioConfig {

    /** Decide que dia é hoje para o usuário. O servidor pode usar UTC, em que à noite já é o dia seguinte. */
    public static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
