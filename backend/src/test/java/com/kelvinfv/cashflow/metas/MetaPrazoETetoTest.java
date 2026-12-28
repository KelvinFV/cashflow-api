package com.kelvinfv.cashflow.metas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.RelogioAjustavel;
import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletResponse;

/** O dia de São Paulo, o teto de metas e a validação. São Paulo está 3 horas atrás do UTC. */
class MetaPrazoETetoTest extends TesteDoPainel {

    @ParameterizedTest
    @CsvSource({
            // 23:59:59 do dia 10 em São Paulo, já dia 11 em UTC.
            "2031-03-11T02:59:59Z, 2031-03-09, ATRASADA, 400",
            "2031-03-11T02:59:59Z, 2031-03-10, EM_ANDAMENTO, 201",
            "2031-03-11T02:59:59Z, 2031-03-11, EM_ANDAMENTO, 201",
            // Meia-noite do dia 11.
            "2031-03-11T03:00:00Z, 2031-03-10, ATRASADA, 400",
            "2031-03-11T03:00:00Z, 2031-03-11, EM_ANDAMENTO, 201",
            "2031-03-11T03:00:00Z, 2031-03-12, EM_ANDAMENTO, 201",
            // Virada do ano e fim de fevereiro bissexto.
            "2032-01-01T02:59:59Z, 2031-12-31, EM_ANDAMENTO, 201",
            "2032-01-01T03:00:00Z, 2031-12-31, ATRASADA, 400",
            "2032-03-01T02:59:59Z, 2032-02-29, EM_ANDAMENTO, 201",
            "2032-03-01T03:00:00Z, 2032-02-29, ATRASADA, 400"})
    void deveUsarODiaDeSaoPauloParaClassificarECriar(Instant agora, String prazo, String situacao, int aoCriar)
            throws Exception {
        long aberta = novaMeta(ana, "Aberta", 100, 99, LocalDate.parse(prazo));
        long concluida = novaMeta(ana, "Concluída", 100, 100, LocalDate.parse(prazo));
        irPara(agora);

        assertThat(ler(METAS + "/" + aberta)).endsWith("\"percentual\":99,\"situacao\":\"" + situacao + "\"}");
        assertThat(ler(METAS + "/" + concluida)).endsWith("\"percentual\":100,\"situacao\":\"CONCLUIDA\"}");
        assertThat(JsonPath.<List<String>>read(ler(METAS), "$[*].situacao")).containsExactly(situacao, "CONCLUIDA");

        MockHttpServletResponse criada = pedir(POST, METAS, meta("Nova", 100, 0, prazo));
        assertThat(criada.getStatus()).isEqualTo(aoCriar);
        if (aoCriar == 400) {
            recusou(criada, "prazo");
            assertThat(corpo(criada)).contains("O prazo não pode estar no passado.");
        }
        // Editar sempre pode, mesmo vencida.
        MockHttpServletResponse editada = pedir(PUT, METAS + "/" + aberta, meta("Aberta", 100, 50, prazo));
        assertThat(editada.getStatus()).isEqualTo(200);
        assertThat(corpo(editada)).endsWith("\"percentual\":50,\"situacao\":\"" + situacao + "\"}");
    }

    @Test
    void deveMudarDeSituacaoConformeAEdicao() throws Exception {
        String rota = METAS + "/" + novaMeta(ana, "Viagem", 100, 0, DIA.minusDays(1));
        assertThat(ler(rota)).contains("ATRASADA");

        assertThat(corpo(pedir(PUT, rota, meta("Viagem", 100, 100, "2031-03-09")))).contains("CONCLUIDA");
        assertThat(corpo(pedir(PUT, rota, meta("Viagem", 101, 100, "2031-03-10")))).contains("EM_ANDAMENTO");
        assertThat(corpo(pedir(PUT, rota, meta("Viagem", 101, 100, "1900-01-01")))).contains("ATRASADA");
    }

    @Test
    void deveAceitarOsExtremosDeValorEPrazo() throws Exception {
        assertThat(corpo(pedir(POST, METAS, meta("a", 1, 1_000_000_000_000L, "2999-12-31"))))
                .endsWith("\"percentual\":100000000000000,\"situacao\":\"CONCLUIDA\"}");
        assertThat(corpo(pedir(POST, METAS, meta("a", 1_000_000_000_000L, 999_999_999_999L, "2032-02-29"))))
                .endsWith("\"percentual\":99,\"situacao\":\"EM_ANDAMENTO\"}");
        assertThat(corpo(pedir(POST, METAS, meta("a", 1_000_000_000_000L, 0, "2031-03-10"))))
                .endsWith("\"percentual\":0,\"situacao\":\"EM_ANDAMENTO\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"3000-01-01\"", "\"2031-02-29\"", "\"2031-04-31\"", "\"31/12/2031\"", "\"\"", "22000",
            "[2031,12,31]", "\"2031-12-31T00:00:00\"", "\"abc\""})
    void deveRecusarPrazoInvalidoAoCriarEAoEditar(String prazo) throws Exception {
        String rota = METAS + "/" + novaMeta(ana, "Viagem", 100, 0, DIA);
        List<String> antes = fotografiaDoBanco();
        String json = "{\"nome\":\"a\",\"valorAlvoCentavos\":1,\"valorGuardadoCentavos\":0,\"prazo\":" + prazo + "}";

        recusou(pedirTexto(POST, METAS, json), "prazo");
        recusou(pedirTexto(PUT, rota, json), "prazo");
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** As sequências vão escapadas no JSON, como um cliente as enviaria. */
    @ParameterizedTest
    @ValueSource(strings = {"a\\u0000b", "\\u0000", "a\\tb", "a\\nb", "a\\u001fb", "a\\u007fb", "a\\u0085b",
            "a\\ud800b", "\\u200b\\u2060", "\\u00a0", "\\u0301", ""})
    void deveRecusarNomeComControleOuSemNadaVisivel(String nome) throws Exception {
        String rota = METAS + "/" + novaMeta(ana, "Viagem", 100, 0, DIA);
        List<String> antes = fotografiaDoBanco();
        String json = "{\"nome\":\"" + nome + "\",\"valorAlvoCentavos\":1,\"valorGuardadoCentavos\":0,"
                + "\"prazo\":\"2031-06-30\"}";

        for (MockHttpServletResponse resposta : List.of(pedirTexto(POST, METAS, json), pedirTexto(PUT, rota, json))) {
            assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(400);
            assertThat(JsonPath.<List<String>>read(corpo(resposta), "$.erros[*].campo")).containsOnly("nome");
        }
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    @Test
    void deveGuardarONomeComoFoiEscrito() throws Exception {
        String familia = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67";
        for (String nome : List.of("Viagem " + familia, "<b>Praia</b> & 'sol' 100%", "ã".repeat(60),
                "\uD83C\uDFD6".repeat(30))) {
            MockHttpServletResponse criada = pedir(POST, METAS, meta(nome, 1, 0, "2031-06-30"));
            assertThat(criada.getStatus()).as(nome).isEqualTo(201);
            assertThat(linha("metas", idDe(criada))).containsEntry("nome", nome);
        }
        recusou(pedir(POST, METAS, meta("\uD83C\uDFD6".repeat(30) + "a", 1, 0, "2031-06-30")), "nome");
    }

    @Test
    void deveApontarTodosOsCamposQueFaltam() throws Exception {
        recusou(pedir(POST, METAS, campos()), "nome", "prazo", "valorAlvoCentavos", "valorGuardadoCentavos");
        for (String valor : List.of("99999999999999999999", "10.5", "\"abc\"", "true")) {
            recusou(pedirTexto(POST, METAS, "{\"nome\":\"a\",\"valorAlvoCentavos\":" + valor
                    + ",\"valorGuardadoCentavos\":0,\"prazo\":\"2031-06-30\"}"), "valorAlvoCentavos");
        }
    }

    @Test
    void deveListarAsDeMesmoPrazoNaOrdemDeCriacao() throws Exception {
        for (String nome : List.of("C", "A", "B")) {
            novaMeta(ana, nome, 100, 0, DIA);
            novaMeta(ana, nome + " pronta", 100, 200, DIA);
        }

        assertThat(JsonPath.<List<String>>read(ler(METAS), "$[*].nome"))
                .containsExactly("C", "A", "B", "C pronta", "A pronta", "B pronta");
    }

    /** As concluídas e as vencidas também contam, e as da Bia não. */
    @Test
    void deveLiberarUmaVagaDepoisDeExcluir() throws Exception {
        long primeira = novaMeta(ana, "Vencida", 100, 0, DIA.minusYears(1));
        for (int i = 0; i < 48; i++) {
            novaMeta(ana, "Pronta " + i, 100, 100, DIA);
        }
        for (int i = 0; i < 50; i++) {
            novaMeta(bia, "Da Bia " + i, 100, 0, DIA);
        }
        Map<String, Object> nova = meta("Nova", 100, 0, "2031-06-30");

        assertThat(pedir(POST, METAS, nova).getStatus()).isEqualTo(201);
        problema(pedir(POST, METAS, nova), 409,
                "Você já tem 50 metas, o máximo permitido. Exclua uma para criar outra.");
        assertThat(pedir(PUT, METAS + "/" + primeira, nova).getStatus()).isEqualTo(200);
        assertThat(pedir(DELETE, METAS + "/" + primeira, null).getStatus()).isEqualTo(204);
        assertThat(pedir(POST, METAS, nova).getStatus()).isEqualTo(201);
        assertThat(pedir(POST, METAS, nova).getStatus()).isEqualTo(409);
        assertThat(contar("metas")).isEqualTo(100);
    }

    @Test
    void deveDevolver401QuandoOUsuarioDoTokenNaoExisteMais() throws Exception {
        jdbc.update("delete from usuarios where id = ?", bia.getId());

        assertThat(executar(requisicao(POST, METAS, tokenBia, meta("a", 1, 0, "2031-06-30"))).getStatus())
                .isEqualTo(401);
        assertThat(contar("metas")).isZero();
    }

    private void irPara(Instant instante) {
        relogio.avancar(Duration.between(RelogioAjustavel.INICIO, instante));
        tokenAna = tokenDe(ana);
    }

    private static Map<String, Object> meta(String nome, long alvo, long guardado, String prazo) {
        return campos("nome", nome, "valorAlvoCentavos", alvo, "valorGuardadoCentavos", guardado, "prazo", prazo);
    }
}
