package com.kelvinfv.cashflow.limites;

import com.kelvinfv.cashflow.auth.TokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Todo POST da API grava, então todos passam por EspacoDoBanco, inclusive os que forem criados depois. Ficam de fora só
 * os que não gravam. As edições que aumentam um texto conferem no próprio service.
 */
@Component
public class GuardaDeEspaco implements HandlerInterceptor, WebMvcConfigurer {

    private static final Set<String> NAO_GRAVAM =
            Set.of("/api/auth/login", "/api/importacoes/analise", "/api/importacoes/previa");

    private static final String CADASTRO = "/api/auth/cadastro";
    private static final String ENTRADA_DE_VISITANTE = "/api/auth/visitante";
    private static final String IMPORTACAO = "/api/importacoes";

    private final EspacoDoBanco espaco;

    public GuardaDeEspaco(EspacoDoBanco espaco) {
        this.espaco = espaco;
    }

    @Override
    public void addInterceptors(InterceptorRegistry interceptores) {
        interceptores.addInterceptor(this).addPathPatterns("/api/**");
    }

    /** Uma rota que não existe não chega a um método de controller, e continua respondendo 404. */
    @Override
    public boolean preHandle(HttpServletRequest requisicao, HttpServletResponse resposta, Object destino) {
        String rota = String.valueOf(requisicao.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        if (requisicao.getMethod().equals("POST") && destino instanceof HandlerMethod && !NAO_GRAVAM.contains(rota)) {
            if (rota.equals(IMPORTACAO)) {
                espaco.conferirAgora(visitante(rota));
            } else {
                espaco.conferir(visitante(rota));
            }
        }
        return true;
    }

    /** O cadastro cria alguém que não vence, mesmo se o pedido vier com o token de um visitante. */
    private static boolean visitante(String rota) {
        if (rota.equals(CADASTRO)) {
            return false;
        }
        return rota.equals(ENTRADA_DE_VISITANTE)
                || SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken autenticado
                && TokenService.deVisitante(autenticado.getToken());
    }
}
