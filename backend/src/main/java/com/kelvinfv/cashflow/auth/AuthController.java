package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.UsuarioLogado;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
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

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    public AutenticacaoResponse cadastrar(@Valid @RequestBody CadastroRequest pedido) {
        return service.cadastrar(pedido);
    }

    @PostMapping("/login")
    @SecurityRequirements
    public AutenticacaoResponse entrar(@Valid @RequestBody LoginRequest pedido) {
        return service.entrar(pedido);
    }

    @GetMapping("/eu")
    public UsuarioResponse eu(@UsuarioLogado Long usuarioId) {
        return service.buscar(usuarioId);
    }
}
