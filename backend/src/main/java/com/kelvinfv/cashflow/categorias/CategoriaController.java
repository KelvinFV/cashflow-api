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
@RequestMapping("/api/categorias")
public class CategoriaController {

    private final CategoriaService service;

    public CategoriaController(CategoriaService service) {
        this.service = service;
    }

    @GetMapping
    public List<CategoriaResponse> listar(@UsuarioLogado Long usuarioId) {
        return service.listar(usuarioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<CategoriaResponse> criar(
            @Valid @RequestBody CategoriaRequest pedido, @UsuarioLogado Long usuarioId) {
        CategoriaResponse categoria = service.criar(pedido, usuarioId);
        return ResponseEntity.created(URI.create("/api/categorias/" + categoria.id())).body(categoria);
    }

    @GetMapping("/{id}")
    public CategoriaResponse buscar(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        return service.buscar(id, usuarioId);
    }

    @PutMapping("/{id}")
    public CategoriaResponse alterar(
            @PathVariable Long id, @Valid @RequestBody CategoriaRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.alterar(id, pedido, usuarioId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        service.excluir(id, usuarioId);
    }
}
