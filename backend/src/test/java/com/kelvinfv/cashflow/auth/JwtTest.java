package com.kelvinfv.cashflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class JwtTest extends TesteDeIntegracao {

    private static final String EMISSOR = "cashflow-api";

    private static final String OUTRA_CHAVE = "outra-chave-ficticia-".repeat(4);

    @Value("${cashflow.jwt.segredo}")
    private String segredo;

    private Usuario ana;
    private String sub;

    @BeforeEach
    void criarUsuario() {
        ana = novoUsuario("ana@exemplo.test");
        sub = ana.getId().toString();
    }

    /** Controle: garante que os demais tokens deste teste são recusados só pelo defeito de cada um. */
    @Test
    void deveAceitarTokenMontadoPeloTesteQuandoTudoEstaCorreto() throws Exception {
        usar(assinar(JWSAlgorithm.HS256, segredo, claims(EMISSOR, sub)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ana.getId()));
    }

    @Test
    void deveRecusarTokenExpirado() throws Exception {
        String token = tokenDe(ana);

        relogio.avancar(Duration.ofMinutes(59));
        usar(token).andExpect(status().isOk());

        relogio.avancar(Duration.ofMinutes(1).plusSeconds(1));
        recusado(usar(token));
    }

    @Test
    void deveRecusarOutroEmissor() throws Exception {
        recusado(usar(assinar(JWSAlgorithm.HS256, segredo, claims("outra-api", sub))));
        recusado(usar(assinar(JWSAlgorithm.HS256, segredo, claims(null, sub))));
    }

    @Test
    void deveRecusarOutraChave() throws Exception {
        recusado(usar(assinar(JWSAlgorithm.HS256, OUTRA_CHAVE, claims(EMISSOR, sub))));
    }

    @Test
    void deveRecusarAlgNone() throws Exception {
        recusado(usar(new PlainJWT(claims(EMISSOR, sub)).serialize()));
    }

    /** Assinado com a chave da própria aplicação: só o algoritmo está errado. */
    @Test
    void deveRecusarHs512() throws Exception {
        recusado(usar(assinar(JWSAlgorithm.HS512, chaveEquivalenteDe64Bytes(), claims(EMISSOR, sub))));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"abc", "ana@exemplo.test", "-1", "1.5", "1 or 1=1", "9999999999999999999"})
    void deveRecusarSubNaoNumerico(String subInvalido) throws Exception {
        recusado(usar(assinar(JWSAlgorithm.HS256, segredo, claims(EMISSOR, subInvalido))));
    }

    @Test
    void deveRecusarTokenDeUsuarioExcluido() throws Exception {
        String token = tokenDe(ana);
        usuarios.deleteById(ana.getId());

        recusado(usar(token));
        recusado(mvc.perform(requisicao(POST, "/api/contas", token, Map.of("nome", "Banco", "tipo", "CORRENTE"))));
        assertThat(jdbc.queryForObject("select count(*) from contas", Integer.class)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/auth/eu", "/api/contas", "/api/contas/1", "/api/rota-que-nao-existe"})
    void deveRecusarRequisicaoSemToken(String rota) throws Exception {
        recusado(mvc.perform(requisicao(GET, rota, null)));
    }

    @Test
    void deveRecusarTokenMalformado() throws Exception {
        recusado(usar("isto-nao-e-um-jwt"));
    }

    private ResultActions usar(String token) throws Exception {
        return mvc.perform(requisicao(GET, "/api/auth/eu", token));
    }

    private static void recusado(ResultActions resposta) throws Exception {
        resposta.andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Não autenticado"))
                .andExpect(jsonPath("$.detail").value("Token ausente, inválido ou expirado."));
    }

    private JWTClaimsSet claims(String emissor, String assunto) {
        Instant agora = relogio.instant();
        return new JWTClaimsSet.Builder().issuer(emissor).subject(assunto)
                .issueTime(Date.from(agora)).expirationTime(Date.from(agora.plusSeconds(600))).build();
    }

    private static String assinar(JWSAlgorithm algoritmo, String chave, JWTClaimsSet claims) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(algoritmo), claims);
        jwt.sign(new MACSigner(chave));
        return jwt.serialize();
    }

    /** O HMAC completa chaves curtas com zeros, então esta chave gera a mesma assinatura que o segredo original. */
    private String chaveEquivalenteDe64Bytes() {
        return segredo + "\u0000".repeat(64 - segredo.length());
    }
}
