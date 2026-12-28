package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.POST;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletResponse;

/** A análise pela API: a parte "dados" opcional, os avisos e a ida e volta do cabeçalho pelo perfil. */
class AnaliseTest extends TesteComTransacoes {

    private static final byte[] ARQUIVO = texto("data;descricao;valor\n01/12/2026;Feira;1,00");

    @Test
    void deveAceitarSemDadosOuComCadaCampoNulo() throws Exception {
        for (Map<String, Object> dados : Arrays.asList(null, campos(),
                campos("separador", null, "temCabecalho", null), campos("separador", "PONTO_E_VIRGULA"),
                campos("separador", null, "temCabecalho", true))) {
            MockHttpServletResponse resposta = analisar(ARQUIVO, dados);
            assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(200);
            assertThat(corpo(resposta)).contains("\"colunas\":[\"data\",\"descricao\",\"valor\"]",
                    "\"perfilId\":null", "\"avisos\":[]", "\"temCabecalho\":true");
        }
        assertThat(corpo(analisar(ARQUIVO, campos("temCabecalho", false))))
                .contains("\"colunas\":[\"Coluna 1\",\"Coluna 2\",\"Coluna 3\"]", "\"temCabecalho\":false",
                        "\"separador\":\"PONTO_E_VIRGULA\"");
    }

    @ParameterizedTest
    @CsvSource({"separador, TAB", "separador, 0", "temCabecalho, talvez"})
    void deveApontarOCampoSemPrefixo(String campo, String valor) throws Exception {
        recusou(analisar(ARQUIVO, campos(campo, valor)), campo);
    }

    @Test
    void deveRecusarCabecalhoFixadoSobreUmaTransacao() throws Exception {
        byte[] semCabecalho = texto("01/12/2026;Feira;1,00\n02/12/2026;Pix;2,00");

        recusou(analisar(semCabecalho, campos("temCabecalho", true)), "temCabecalho");
        Map<String, Object> pedido = campos("contaId", novaConta(ana, "Banco"), "layout", layout());
        recusou(enviarArquivo(IMPORTACOES + "/previa", semCabecalho, pedido, tokenAna), "layout.temCabecalho");
        recusou(enviarArquivo(IMPORTACOES, semCabecalho, pedido, tokenAna), "layout.temCabecalho");
        assertThat(contar("transacoes")).isZero();
    }

    /** A tela salva "colunas" como "cabecalho", sem mudar nada. O próximo arquivo do banco tem de achar o perfil. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "Data;;Valor|1,00",
        "Data;Histórico;Valor;|1,00;",
        "Data;Histórico;Valor;;|1,00;x;y",
        "\uFEFFData;\"Histórico, \"\"do\"\" mês\";Valor|1,00",
        "Data;\"Nome~da loja\";Valor|1,00"
    })
    void deveAcharOPerfilSalvoComAsColunasDaAnalise(String escrito, String fim) throws Exception {
        String cabecalho = escrito.replace('~', '\n');
        String primeiro = cabecalho + "\n01/12/2026;Feira;" + fim;
        List<String> colunas = JsonPath.read(corpo(analisar(texto(primeiro), null)), "$.colunas");
        assertThat(colunas).noneMatch(String::isBlank);

        MockHttpServletResponse perfil = executar(requisicao(POST, PERFIS, tokenAna,
                campos("nome", "Banco", "layout", layout(), "cabecalho", colunas)));
        assertThat(perfil.getStatus()).as(corpo(perfil)).isEqualTo(201);

        String proximo = cabecalho.toUpperCase() + "\n02/12/2026;Pix;2,00\n03/12/2026;Luz;3,00;;;;";
        assertThat(corpo(analisar(texto(proximo), null))).contains("\"perfilId\":" + idDe(perfil));
        assertThat(corpo(analisar(texto(proximo.replace("DATA", "SALDO")), null))).contains("\"perfilId\":null");
    }

    private MockHttpServletResponse analisar(byte[] arquivo, Map<String, Object> dados) throws Exception {
        return enviarArquivo(IMPORTACOES + "/analise", arquivo, dados, tokenAna);
    }

    private static byte[] texto(String conteudo) {
        return conteudo.getBytes(StandardCharsets.UTF_8);
    }

    private static void recusou(MockHttpServletResponse resposta, String campo) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(400);
        assertThat(corpo(resposta)).contains("\"erros\":[{\"campo\":\"" + campo + "\",");
    }
}
