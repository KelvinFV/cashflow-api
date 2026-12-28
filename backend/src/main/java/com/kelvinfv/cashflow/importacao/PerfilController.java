package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.UsuarioLogado;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/importacoes/perfis")
public class PerfilController {

    private final PerfilService service;

    public PerfilController(PerfilService service) {
        this.service = service;
    }

    @GetMapping
    public List<PerfilResponse> listar(@UsuarioLogado Long usuarioId) {
        return service.listar(usuarioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<PerfilResponse> criar(
            @Valid @RequestBody PerfilRequest pedido, @UsuarioLogado Long usuarioId) {
        PerfilResponse perfil = service.criar(pedido, usuarioId);
        return ResponseEntity.created(URI.create("/api/importacoes/perfis/" + perfil.id())).body(perfil);
    }

    @GetMapping("/{id}")
    public PerfilResponse buscar(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        return service.buscar(id, usuarioId);
    }

    @PutMapping("/{id}")
    public PerfilResponse alterar(
            @PathVariable Long id, @Valid @RequestBody PerfilRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.alterar(id, pedido, usuarioId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        service.excluir(id, usuarioId);
    }
}
