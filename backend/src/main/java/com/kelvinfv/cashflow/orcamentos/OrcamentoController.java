package com.kelvinfv.cashflow.orcamentos;

import com.kelvinfv.cashflow.comum.MesFiltro;
import com.kelvinfv.cashflow.comum.UsuarioLogado;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/orcamentos")
public class OrcamentoController {

    private final OrcamentoService service;

    public OrcamentoController(OrcamentoService service) {
        this.service = service;
    }

    @GetMapping
    public List<OrcamentoResponse> listar(
            @Valid @ParameterObject MesFiltro filtro, @UsuarioLogado Long usuarioId) {
        return service.listar(filtro.mes(), usuarioId);
    }

    /** Sem cabeçalho Location, porque não há rota para ler um orçamento sozinho. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrcamentoResponse criar(@Valid @RequestBody OrcamentoRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.criar(pedido, usuarioId);
    }

    @PutMapping("/{id}")
    public OrcamentoResponse alterar(
            @PathVariable Long id, @Valid @RequestBody LimiteRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.alterar(id, pedido, usuarioId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @UsuarioLogado Long usuarioId) {
        service.excluir(id, usuarioId);
    }

    @PostMapping("/copiar")
    public CopiaResponse copiar(@Valid @RequestBody CopiaRequest pedido, @UsuarioLogado Long usuarioId) {
        return service.copiar(pedido.mes(), usuarioId);
    }
}
