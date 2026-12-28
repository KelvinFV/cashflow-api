package com.kelvinfv.cashflow.relatorios;

import com.kelvinfv.cashflow.comum.MesFiltro;
import com.kelvinfv.cashflow.comum.UsuarioLogado;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/relatorios")
public class RelatorioController {

    private final RelatorioService service;

    public RelatorioController(RelatorioService service) {
        this.service = service;
    }

    @GetMapping("/resumo")
    public ResumoResponse resumo(@Valid @ParameterObject MesFiltro filtro, @UsuarioLogado Long usuarioId) {
        return service.resumo(filtro.mes(), usuarioId);
    }

    @GetMapping("/gastos-por-categoria")
    public GastosResponse gastosPorCategoria(
            @Valid @ParameterObject MesFiltro filtro, @UsuarioLogado Long usuarioId) {
        return service.gastosPorCategoria(filtro.mes(), usuarioId);
    }

    @GetMapping("/evolucao")
    public EvolucaoResponse evolucao(@Valid @ParameterObject MesFiltro filtro, @UsuarioLogado Long usuarioId) {
        return service.evolucao(filtro.mes(), usuarioId);
    }

    @GetMapping("/maiores-estabelecimentos")
    public EstabelecimentosResponse maioresEstabelecimentos(
            @Valid @ParameterObject EstabelecimentosFiltro filtro, @UsuarioLogado Long usuarioId) {
        return service.maioresEstabelecimentos(filtro.mes(), filtro.limite(), usuarioId);
    }
}
