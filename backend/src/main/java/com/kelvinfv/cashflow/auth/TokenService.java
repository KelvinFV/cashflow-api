package com.kelvinfv.cashflow.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

    static final String EMISSOR = "cashflow-api";

    /** Só vai no token de visitante, que FiltroDoUsuario confere no banco. */
    private static final String VISITANTE = "visitante";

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

    public Token emitir(Usuario usuario) {
        // O JWT guarda datas em segundos; truncar mantém o expiraEm igual ao exp do token.
        Instant agora = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiraEm = agora.plus(validade).truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(EMISSOR)
                .subject(usuario.getId().toString())
                .issuedAt(agora)
                .expiresAt(expiraEm);
        if (usuario.isVisitante()) {
            claims.claim(VISITANTE, true);
        }
        JwsHeader cabecalho = JwsHeader.with(MacAlgorithm.HS256).build();
        String valor = encoder.encode(JwtEncoderParameters.from(cabecalho, claims.build())).getTokenValue();
        return new Token(valor, expiraEm);
    }

    public Duration getValidade() {
        return validade;
    }

    public static boolean deVisitante(Jwt token) {
        return Boolean.TRUE.equals(token.getClaim(VISITANTE));
    }

    public record Token(String valor, Instant expiraEm) {
    }
}
