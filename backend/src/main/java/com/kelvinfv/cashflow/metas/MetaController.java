package com.kelvinfv.cashflow.metas;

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
@RequestMapping("/api/metas")
public class MetaController {

    private final MetaService service;

    public MetaController(MetaService service) {
        this.service = service;
    }

    @GetMapping
    public List<MetaResponse> listar(@UsuarioLogado Long usuarioId) {
        return service.listar(usuarioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<MetaResponse> criar(
            @Valid @RequestBody MetaRequest pedido, @UsuarioLogado Long usuarioId) {
        MetaResponse meta = service.criar(pedido, usuarioId);
        return ResponseEntity.created(URI.create("/api/metas/" + meta.id())).body(meta);
    }

    @GetMapping("/{id}")
    public MetaResponse buscar(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        return service.buscar(id, usuarioId);
    }

    @PutMapping("/{id}")
    public MetaResponse alterar(
            @PathVariable Long id, @Valid @RequestBody MetaRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.alterar(id, pedido, usuarioId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        service.excluir(id, usuarioId);
    }
}
