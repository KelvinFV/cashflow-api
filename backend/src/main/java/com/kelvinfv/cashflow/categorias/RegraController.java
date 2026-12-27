package com.kelvinfv.cashflow.categorias;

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
@RequestMapping("/api/regras")
public class RegraController {

    private final RegraService service;

    public RegraController(RegraService service) {
        this.service = service;
    }

    @GetMapping
    public List<RegraResponse> listar(@UsuarioLogado Long usuarioId) {
        return service.listar(usuarioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<RegraResponse> criar(
            @Valid @RequestBody RegraRequest pedido, @UsuarioLogado Long usuarioId) {
        RegraResponse regra = service.criar(pedido, usuarioId);
        return ResponseEntity.created(URI.create("/api/regras/" + regra.id())).body(regra);
    }

    @GetMapping("/{id}")
    public RegraResponse buscar(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        return service.buscar(id, usuarioId);
    }

    @PutMapping("/{id}")
    public RegraResponse alterar(
            @PathVariable Long id, @Valid @RequestBody RegraRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.alterar(id, pedido, usuarioId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        service.excluir(id, usuarioId);
    }

    @PostMapping("/reaplicar")
    public ReaplicacaoResponse reaplicar(@UsuarioLogado Long usuarioId) {
        return service.reaplicar(usuarioId);
    }
}
