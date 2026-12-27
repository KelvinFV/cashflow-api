package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.LimiteDoCorpo;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
public class SegurancaConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** O tamanho mínimo do segredo é conferido antes, em ConfiguracaoObrigatoria. */
    @Bean
    public SecretKey chaveJwt(@Value("${cashflow.jwt.segredo}") String segredo) {
        return new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey chaveJwt) {
        return NimbusJwtEncoder.withSecretKey(chaveJwt).algorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    public JwtDecoder jwtDecoder(SecretKey chaveJwt, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(chaveJwt)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Sem tolerância: quem emite e quem valida é a mesma aplicação, e o expiraEm da resposta fica exato.
        JwtTimestampValidator validade = new JwtTimestampValidator(Duration.ZERO);
        validade.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                validade,
                new JwtIssuerValidator(TokenService.EMISSOR),
                new JwtClaimValidator<String>("sub", sub -> sub != null && sub.matches("[0-9]{1,18}"))));
        return decoder;
    }

    @Bean
    public SecurityFilterChain filtrosDeSeguranca(
            HttpSecurity http,
            @Value("${cashflow.cors.origens}") List<String> origens,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver erros) throws Exception {
        // Os erros dos filtros são entregues ao TratadorDeErros, para saírem no mesmo formato dos demais.
        AuthenticationEntryPoint naoAutenticado =
                (requisicao, resposta, erro) -> erros.resolveException(requisicao, resposta, null, erro);
        AccessDeniedHandler acessoNegado =
                (requisicao, resposta, erro) -> erros.resolveException(requisicao, resposta, null, erro);

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilter(filtroCors(origens, erros))
                // Depois do CORS, para o frontend conseguir ler o 413; antes da autenticação, que pode ler o corpo.
                .addFilterAfter(new LimiteDoCorpo(erros), CorsFilter.class)
                .authorizeHttpRequests(rotas -> rotas
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/cadastro", "/api/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**")
                            .permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(recursos -> recursos
                        .jwt(jwt -> { })
                        .authenticationEntryPoint(naoAutenticado)
                        .accessDeniedHandler(acessoNegado))
                .exceptionHandling(excecoes -> excecoes
                        .authenticationEntryPoint(naoAutenticado)
                        .accessDeniedHandler(acessoNegado))
                .build();
    }

    private static CorsFilter filtroCors(List<String> origens, HandlerExceptionResolver erros) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origens);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Location"));
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource rotas = new UrlBasedCorsConfigurationSource();
        rotas.registerCorsConfiguration("/**", cors);

        CorsFilter filtro = new CorsFilter(rotas);
        filtro.setCorsProcessor(new DefaultCorsProcessor() {
            @Override
            public boolean processRequest(CorsConfiguration config, HttpServletRequest requisicao,
                    HttpServletResponse resposta) throws IOException {
                boolean aceita = super.processRequest(config, requisicao, resposta);
                if (!aceita) {
                    erros.resolveException(requisicao, resposta, null, new AccessDeniedException("CORS"));
                }
                return aceita;
            }

            @Override
            protected void rejectRequest(ServerHttpResponse resposta) {
                // A resposta de recusa é escrita em processRequest, como ProblemDetail.
            }
        });
        return filtro;
    }
}
