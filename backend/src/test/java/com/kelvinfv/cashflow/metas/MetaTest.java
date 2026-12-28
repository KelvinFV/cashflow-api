package com.kelvinfv.cashflow.metas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;

/** O relógio dos testes está em 10/03/2031, 12:00 UTC (9:00 em São Paulo). */
class MetaTest extends TesteComTransacoes {

    @Autowired
    private MetaService metas;

    @Test
    void deveCriarLerAlterarEExcluir() throws Exception {
        MockHttpServletResponse criada = pedir(POST, METAS, meta("  Viagem ", 30_000, 10_000, "2031-06-30"));
        assertThat(criada.getStatus()).isEqualTo(201);
        long id = idDe(criada);
        String rota = METAS + "/" + id;
        assertThat(criada.getHeader("Location")).isEqualTo(rota);
        assertThat(corpo(criada)).isEqualTo("{\"id\":" + id + ",\"nome\":\"Viagem\",\"valorAlvoCentavos\":30000,"
                + "\"valorGuardadoCentavos\":10000,\"prazo\":\"2031-06-30\",\"percentual\":33,"
                + "\"situacao\":\"EM_ANDAMENTO\"}");
        assertThat(corpo(pedir(GET, rota, null))).isEqualTo(corpo(criada));

        MockHttpServletResponse alterada = pedir(PUT, rota, meta("Praia", 30_000, 45_000, "2031-06-30"));
        assertThat(alterada.getStatus()).isEqualTo(200);
        assertThat(corpo(alterada)).contains("\"nome\":\"Praia\"", "\"percentual\":150,\"situacao\":\"CONCLUIDA\"");

        assertThat(pedir(DELETE, rota, null).getStatus()).isEqualTo(204);
        assertThat(pedir(GET, rota, null).getStatus()).isEqualTo(404);
    }

    @Test
    void deveListarAsAbertasPorPrazoEDepoisAsConcluidas() throws Exception {
        novaMeta(ana, "Concluída", 100, 100, DIA.minusDays(9));
        novaMeta(ana, "Longe", 100, 0, DIA.plusDays(9));
        novaMeta(ana, "Atrasada", 100, 99, DIA.minusDays(1));

        String corpo = corpo(pedir(GET, METAS, null));

        assertThat(JsonPath.<List<String>>read(corpo, "$[*].nome")).containsExactly("Atrasada", "Longe", "Concluída");
        assertThat(JsonPath.<List<String>>read(corpo, "$[*].situacao"))
                .containsExactly("ATRASADA", "EM_ANDAMENTO", "CONCLUIDA");
    }

    @Test
    void deveRecusarPrazoNoPassadoSoAoCriar() throws Exception {
        recusou(pedir(POST, METAS, meta("Viagem", 100, 0, "2031-03-09")), "prazo");
        assertThat(pedir(POST, METAS, meta("Viagem", 100, 0, "2031-03-10")).getStatus()).isEqualTo(201);

        long vencida = novaMeta(ana, "Vencida", 100, 0, DIA.minusYears(1));
        MockHttpServletResponse alterada = pedir(PUT, METAS + "/" + vencida, meta("Vencida", 100, 50, "2030-03-10"));
        assertThat(alterada.getStatus()).isEqualTo(200);
        assertThat(corpo(alterada)).contains("\"situacao\":\"ATRASADA\"");
    }

    /** Às 2:59 UTC do dia 11 ainda é dia 10 em São Paulo; às 3:00 já é dia 11. */
    @Test
    void deveUsarODiaDeSaoPaulo() throws Exception {
        long id = novaMeta(ana, "Viagem", 100, 0, LocalDate.of(2031, 3, 10));

        relogio.avancar(Duration.ofHours(14).plusMinutes(59));
        tokenAna = tokenDe(ana);
        assertThat(corpo(pedir(GET, METAS + "/" + id, null))).contains("EM_ANDAMENTO");
        assertThat(pedir(POST, METAS, meta("Hoje", 100, 0, "2031-03-10")).getStatus()).isEqualTo(201);

        relogio.avancar(Duration.ofMinutes(1));
        assertThat(corpo(pedir(GET, METAS + "/" + id, null))).contains("ATRASADA");
        recusou(pedir(POST, METAS, meta("Ontem", 100, 0, "2031-03-10")), "prazo");
    }

    @Test
    void deveRecusarCamposInvalidos() throws Exception {
        long id = novaMeta(ana, "Viagem", 100, 0, DIA);
        Map<Map<String, Object>, String> invalidos = Map.of(
                meta(" ", 100, 0, "2031-06-30"), "nome",
                meta("a".repeat(61), 100, 0, "2031-06-30"), "nome",
                meta("a", 0, 0, "2031-06-30"), "valorAlvoCentavos",
                meta("a", 1_000_000_000_001L, 0, "2031-06-30"), "valorAlvoCentavos",
                meta("a", 100, -1, "2031-06-30"), "valorGuardadoCentavos",
                meta("a", 100, 1_000_000_000_001L, "2031-06-30"), "valorGuardadoCentavos",
                meta("a", 100, null, "2031-06-30"), "valorGuardadoCentavos",
                meta("a", 100, 0, null), "prazo",
                meta("a", 100, 0, "+999999999-12-31"), "prazo",
                meta("a", 100, 0, "1899-12-31"), "prazo");

        for (Map.Entry<Map<String, Object>, String> invalido : invalidos.entrySet()) {
            recusou(pedir(POST, METAS, invalido.getKey()), invalido.getValue());
            recusou(pedir(PUT, METAS + "/" + id, invalido.getKey()), invalido.getValue());
        }
        assertThat(contar("metas")).isEqualTo(1);
    }

    @Test
    void naoDevePassarDe50MetasComCriacoesSimultaneas() throws Exception {
        for (int i = 0; i < 49; i++) {
            novaMeta(ana, "Meta " + i, 100, 0, DIA);
        }

        MockHttpServletResponse excedente = disputar(
                () -> metas.criar(new MetaRequest("Última", 100L, 0L, DIA), ana.getId()),
                () -> pedir(POST, METAS, meta("A mais", 100, 0, "2031-06-30")));

        assertThat(excedente.getStatus()).isEqualTo(409);
        assertThat(corpo(excedente))
                .contains("Você já tem 50 metas, o máximo permitido. Exclua uma para criar outra.");
        assertThat(contar("metas")).isEqualTo(50);
    }

    private static Map<String, Object> meta(String nome, Object alvo, Object guardado, String prazo) {
        return campos("nome", nome, "valorAlvoCentavos", alvo, "valorGuardadoCentavos", guardado, "prazo", prazo);
    }

    private MockHttpServletResponse pedir(HttpMethod metodo, String rota, Map<String, Object> corpo) throws Exception {
        return executar(corpo == null
                ? requisicao(metodo, rota, tokenAna) : requisicao(metodo, rota, tokenAna, corpo));
    }

    private static void recusou(MockHttpServletResponse resposta, String campo) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(400);
        assertThat(JsonPath.<List<String>>read(corpo(resposta), "$.erros[*].campo")).containsExactly(campo);
    }
}
