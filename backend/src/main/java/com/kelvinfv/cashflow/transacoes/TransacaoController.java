package com.kelvinfv.cashflow.transacoes;

import com.kelvinfv.cashflow.comum.UsuarioLogado;
import jakarta.validation.Valid;
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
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
@RequestMapping("/api/transacoes")
public class TransacaoController {

    private final TransacaoService service;

    public TransacaoController(TransacaoService service) {
        this.service = service;
    }

    @GetMapping
    public PaginaResponse<TransacaoResponse> listar(
            @Valid @ParameterObject TransacaoFiltro filtro, @UsuarioLogado Long usuarioId) {
        return service.listar(filtro, usuarioId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<TransacaoResponse> criar(
            @Valid @RequestBody NovaTransacaoRequest pedido, @UsuarioLogado Long usuarioId) {
        TransacaoResponse transacao = service.criar(pedido, usuarioId);
        return ResponseEntity.created(URI.create("/api/transacoes/" + transacao.id())).body(transacao);
    }

    @GetMapping("/{id}")
    public TransacaoResponse buscar(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        return service.buscar(id, usuarioId);
    }

    @PutMapping("/{id}")
    public TransacaoResponse editar(
            @PathVariable Long id, @Valid @RequestBody EdicaoTransacaoRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.editar(id, pedido, usuarioId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        service.excluir(id, usuarioId);
    }
}
