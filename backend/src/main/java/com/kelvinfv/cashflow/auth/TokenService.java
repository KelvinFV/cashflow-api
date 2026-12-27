package com.kelvinfv.cashflow.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

    static final String EMISSOR = "cashflow-api";

    private final JwtEncoder encoder;
    private final Clock clock;
    private final Duration validade;

    public TokenService(JwtEncoder encoder, Clock clock, @Value("${cashflow.jwt.validade}") Duration validade) {
        if (validade.toSeconds() < 1) {
            throw new IllegalArgumentException("cashflow.jwt.validade (JWT_VALIDADE) precisa ser de pelo menos 1 segundo.");
        }
        this.encoder = encoder;
        this.clock = clock;
        this.validade = validade;
    }

    public Token emitir(Long usuarioId) {
        // O JWT guarda datas em segundos; truncar mantém o expiraEm igual ao exp do token.
        Instant agora = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiraEm = agora.plus(validade).truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(EMISSOR)
                .subject(usuarioId.toString())
                .issuedAt(agora)
                .expiresAt(expiraEm)
                .build();
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
        String valor = encoder.encode(JwtEncoderParameters.from(cabecalho, claims)).getTokenValue();
        return new Token(valor, expiraEm);
    }

    public record Token(String valor, Instant expiraEm) {
    }
}
