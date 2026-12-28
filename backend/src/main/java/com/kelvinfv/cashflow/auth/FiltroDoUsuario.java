package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.limites.LimitesDeAcesso;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Roda logo depois de o token ser validado. Limita os pedidos de cada usuário e recusa o token de um visitante que já
 * foi apagado. A consulta ao banco é só para visitantes: quem tem cadastro não é apagado enquanto o token vale.
 */
class FiltroDoUsuario extends OncePerRequestFilter {

    private final LimitesDeAcesso limites;
    private final UsuarioRepository usuarios;
    private final HandlerExceptionResolver erros;

    FiltroDoUsuario(LimitesDeAcesso limites, UsuarioRepository usuarios, HandlerExceptionResolver erros) {
        this.limites = limites;
        this.usuarios = usuarios;
        this.erros = erros;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain filtros)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken autenticado) {
            try {
                conferir(autenticado.getToken());
            } catch (RuntimeException erro) {
                erros.resolveException(requisicao, resposta, null, erro);
                return;
            }
        }
        filtros.doFilter(requisicao, resposta);
    }

    private void conferir(Jwt token) {
        Long usuarioId = Long.valueOf(token.getSubject());
        limites.usuario(usuarioId);
        if (TokenService.deVisitante(token) && !usuarios.existsByIdAndVisitanteTrue(usuarioId)) {
            throw new InsufficientAuthenticationException("O visitante do token não existe mais");
        }
    }
}
