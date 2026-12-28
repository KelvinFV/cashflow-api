package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.LimiteDoCorpo;
import com.kelvinfv.cashflow.limites.LimitesDeAcesso;
import jakarta.servlet.DispatcherType;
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
import org.springframework.security.config.Customizer;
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
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
public class SegurancaConfig {

    @Bean
    public PasswordEncoder passwordEncoder(@Value("${cashflow.senhas.vagas}") int vagas,
            @Value("${cashflow.senhas.espera}") Duration espera) {
        return new SenhasComVagas(new BCryptPasswordEncoder(), vagas, espera);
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
            LimitesDeAcesso limites,
            UsuarioRepository usuarios,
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
                .cors(Customizer.withDefaults())
                // Depois do CORS, para o frontend conseguir ler o 413; antes da autenticação, que pode ler o corpo.
                .addFilterAfter(new LimiteDoCorpo(erros), CorsFilter.class)
                .addFilterAfter(new FiltroDoUsuario(limites, usuarios, erros), BearerTokenAuthenticationFilter.class)
                .authorizeHttpRequests(rotas -> rotas
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/cadastro", "/api/auth/login").permitAll()
                        // Sem o perfil demo, a rota não existe, e liberada aqui ela responde 404 em vez de 401.
                        .requestMatchers(HttpMethod.POST, "/api/auth/visitante").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/saude").permitAll()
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

    /** O Spring Security encontra este bean pelo nome. Origem fora da lista recebe 403 antes de chegar à API. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${cashflow.cors.origens}") List<String> origens) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origens);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cors.setExposedHeaders(List.of("Location", "Retry-After"));
        cors.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource rotas = new UrlBasedCorsConfigurationSource();
        rotas.registerCorsConfiguration("/**", cors);
        return rotas;
    }
}
