package com.kelvinfv.cashflow.contas;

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
@RequestMapping("/api/contas")
public class ContaController {

    private final ContaService service;

    public ContaController(ContaService service) {
        this.service = service;
    }

    @GetMapping
    public List<ContaResponse> listar(@UsuarioLogado Long usuarioId) {
        return service.listar(usuarioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ContaResponse> criar(
            @Valid @RequestBody ContaRequest pedido, @UsuarioLogado Long usuarioId) {
        ContaResponse conta = service.criar(pedido, usuarioId);
        return ResponseEntity.created(URI.create("/api/contas/" + conta.id())).body(conta);
    }

    @GetMapping("/{id}")
    public ContaResponse buscar(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        return service.buscar(id, usuarioId);
    }

    @PutMapping("/{id}")
    public ContaResponse alterar(
            @PathVariable Long id, @Valid @RequestBody ContaRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.alterar(id, pedido, usuarioId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        service.excluir(id, usuarioId);
    }
}
