package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.UsuarioLogado;
import com.kelvinfv.cashflow.limites.LimitesDeAcesso;
import com.kelvinfv.cashflow.limites.OrigemDoPedido;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;
    private final LimitesDeAcesso limites;
    private final OrigemDoPedido origem;

    public AuthController(AuthService service, LimitesDeAcesso limites, OrigemDoPedido origem) {
        this.service = service;
        this.limites = limites;
        this.origem = origem;
    }

    @PostMapping("/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    public AutenticacaoResponse cadastrar(@Valid @RequestBody CadastroRequest pedido,
            HttpServletRequest requisicao) {
        limites.cadastro(origem.de(requisicao));
        return service.cadastrar(pedido);
    }

    @PostMapping("/login")
    @SecurityRequirements
    public AutenticacaoResponse entrar(@Valid @RequestBody LoginRequest pedido, HttpServletRequest requisicao) {
        return limites.login(pedido.email(), origem.de(requisicao), () -> service.entrar(pedido));
    }

    @GetMapping("/eu")
    public UsuarioResponse eu(@UsuarioLogado Long usuarioId) {
        return service.buscar(usuarioId);
    }
}
