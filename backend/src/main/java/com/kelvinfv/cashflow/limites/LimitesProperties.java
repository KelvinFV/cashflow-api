package com.kelvinfv.cashflow.limites;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Os valores e o motivo de cada um estão em application.yml. */
@ConfigurationProperties("cashflow.limites")
public record LimitesProperties(String cabecalhoDoIp, Login login, PorIp cadastro, Visitante visitante,
        Limite porUsuario) {

    public record Login(Limite porEmail, Limite porIp, Limite global) {
    }

    public record PorIp(Limite porIp, Limite global) {
    }

    /** A rede é o /48 de um IPv6. */
    public record Visitante(Limite porIp, Limite porRede, Limite global) {
    }
}
