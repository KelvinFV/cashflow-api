package com.kelvinfv.cashflow.apoio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/** Uma conta e duas categorias da Ana, com atalhos para os testes de orçamentos, metas e relatórios. */
public abstract class TesteDoPainel extends TesteComTransacoes {

    protected long conta;
    protected long mercado;
    protected long lazer;

    @BeforeEach
    void criarContaECategorias() {
        conta = novaConta(ana, "Banco");
        mercado = novaCategoria(ana, "Mercado");
        lazer = novaCategoria(ana, "Lazer");
    }

    protected long lancar(String data, long valor, Long categoria) {
        return lancar(data, "Lançamento", valor, categoria);
    }

    protected long lancar(String data, String descricao, long valor, Long categoria) {
        return novaTransacao(ana, conta, LocalDate.parse(data), descricao, valor, categoria, false);
    }

    protected MockHttpServletResponse pedir(HttpMethod metodo, String rota, Map<String, Object> corpo)
            throws Exception {
        return executar(corpo == null
                ? requisicao(metodo, rota, tokenAna) : requisicao(metodo, rota, tokenAna, corpo));
    }

    /** Para corpos que o serializador não produziria, como um número que não cabe em um long. */
    protected MockHttpServletResponse pedirTexto(HttpMethod metodo, String rota, String json) throws Exception {
        return executar(requisicao(metodo, rota, tokenAna).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected String ler(String rota) throws Exception {
        MockHttpServletResponse resposta = pedir(GET, rota, null);
        assertThat(resposta.getStatus()).as("%s %s", rota, corpo(resposta)).isEqualTo(200);
        return corpo(resposta);
    }

    protected MockHttpServletResponse copiarPara(String mes) throws Exception {
        return pedir(POST, ORCAMENTOS + "/copiar", campos("mes", mes));
    }

    protected static void copiou(MockHttpServletResponse resposta, int copiados) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(200);
        assertThat(corpo(resposta)).isEqualTo("{\"copiados\":" + copiados + "}");
    }

    protected static void recusou(MockHttpServletResponse resposta, String... camposComErro) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(400);
        assertThat(resposta.getContentType()).startsWith("application/problem+json");
        assertThat(JsonPath.<List<String>>read(corpo(resposta), "$.erros[*].campo")).containsExactly(camposComErro);
    }

    protected static void problema(MockHttpServletResponse resposta, int status, String detalhe) throws Exception {
        assertThat(resposta.getStatus()).as(corpo(resposta)).isEqualTo(status);
        assertThat(resposta.getContentType()).startsWith("application/problem+json");
        assertThat(corpo(resposta)).contains("\"detail\":\"" + detalhe + "\"");
    }
}
