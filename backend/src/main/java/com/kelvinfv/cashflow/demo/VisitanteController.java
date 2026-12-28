package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.auth.AutenticacaoResponse;
import com.kelvinfv.cashflow.comum.UsuarioLogado;
import com.kelvinfv.cashflow.limites.LimitesDeAcesso;
import com.kelvinfv.cashflow.limites.OrigemDoPedido;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Sem o perfil demo, este controller não existe, e a rota responde 404. */
@RestController
@Profile("demo")
class VisitanteController {

    private final VisitanteService service;
    private final LimitesDeAcesso limites;
    private final OrigemDoPedido origem;

    VisitanteController(VisitanteService service, LimitesDeAcesso limites, OrigemDoPedido origem) {
        this.service = service;
        this.limites = limites;
        this.origem = origem;
    }

    @PostMapping("/api/auth/visitante")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    AutenticacaoResponse entrar(HttpServletRequest requisicao) {
        limites.visitante(origem.de(requisicao));
        return service.entrar();
    }

    @DeleteMapping("/api/auth/visitante")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sair(@UsuarioLogado Long usuarioId) {
        service.sair(usuarioId);
    }
}
