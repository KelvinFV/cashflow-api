package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Troca os limites do bean por um byte, para o banco de teste contar como cheio. */
class EspacoDoBancoTest extends TesteComTransacoes {

    private static final String SENHA = "senha-ficticia-1";

    @Autowired
    private EspacoDoBanco espaco;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mapeamentos;

    @AfterEach
    void esvaziar() {
        limitar(DataSize.ofMegabytes(300), DataSize.ofMegabytes(900));
    }

    private void limitarA(DataSize limite) {
        limitar(limite, limite);
    }

    private void limitar(DataSize cadastro, DataSize visitante) {
        ReflectionTestUtils.setField(espaco, "limiteCadastro", cadastro);
        ReflectionTestUtils.setField(espaco, "limiteVisitante", visitante);
        ReflectionTestUtils.setField(espaco, "ultima", null);
    }

    /** As rotas vêm do próprio Spring: um POST novo que grave entra aqui sozinho. */
    @Test
    void deveRecusarTodoPostQueGravaENaoOsOutros() throws Exception {
        TreeSet<String> rotas = new TreeSet<>();
        mapeamentos.getHandlerMethods().forEach((mapeamento, metodo) -> {
            if (mapeamento.getMethodsCondition().getMethods().contains(RequestMethod.POST)) {
                rotas.addAll(mapeamento.getPatternValues());
            }
        });
        assertThat(rotas).contains("/api/auth/cadastro", CONTAS, TRANSACOES, IMPORTACOES);
        limitarA(DataSize.ofBytes(1));

        for (String rota : rotas) {
            boolean grava = !List.of("/api/auth/login", IMPORTACOES + "/analise", IMPORTACOES + "/previa")
                    .contains(rota);
            MockHttpServletResponse resposta = rota.equals(IMPORTACOES)
                    ? enviarArquivo(rota, extrato("10/03/2031;Pix;1,00"), Map.of(), tokenAna)
                    : executar(requisicao(POST, rota, tokenAna, Map.of()));
            if (grava) {
                assertThat(resposta.getStatus()).as(rota).isEqualTo(503);
                assertThat(resposta.getContentType()).startsWith("application/problem+json");
                assertThat(corpo(resposta)).contains("Acabou o espaço reservado para quem tem cadastro.");
            } else {
                assertThat(resposta.getStatus()).as(rota).isNotEqualTo(503);
            }
        }
        assertThat(executar(requisicao(POST, CONTAS, null, Map.of())).getStatus()).isEqualTo(401);
        assertThat(executar(requisicao(POST, "/api/nao-existe", tokenAna, Map.of())).getStatus()).isEqualTo(404);
    }

    @Test
    void deveManterLoginLeituraEdicaoEExclusaoComOBancoCheio() throws Exception {
        assertThat(executar(requisicao(POST, "/api/auth/cadastro", null,
                Map.of("nome", "Caio", "email", "caio@exemplo.test", "senha", SENHA))).getStatus()).isEqualTo(201);
        long conta = novaConta(ana, "Banco");
        String transacao = TRANSACOES + "/" + novaTransacao(ana, conta, "Feira", null, false);
        limitarA(DataSize.ofBytes(1));

        assertThat(executar(requisicao(POST, "/api/auth/login", null,
                Map.of("email", "caio@exemplo.test", "senha", SENHA))).getStatus()).isEqualTo(200);
        assertThat(executar(requisicao(GET, TRANSACOES, tokenAna)).getStatus()).isEqualTo(200);
        assertThat(executar(requisicao(PUT, transacao, tokenAna, campos("descricao", "Fruta"))).getStatus())
                .isEqualTo(200);
        assertThat(executar(requisicao(PUT, transacao, tokenAna, campos("descricao", "Fruta e pão"))).getStatus())
                .as("cresce").isEqualTo(503);
        assertThat(executar(requisicao(DELETE, transacao, tokenAna)).getStatus()).isEqualTo(204);
        assertThat(executar(requisicao(DELETE, CONTAS + "/" + conta, tokenAna)).getStatus()).isEqualTo(204);
    }

    /** A parte de quem tem cadastro pode encher por abuso, e a demo precisa continuar. */
    @Test
    void deveSepararOEspacoDosVisitantesDoDeQuemTemCadastro() throws Exception {
        String visitante = tokenDe(usuarios.saveAndFlush(Usuario.visitante(relogio.instant())));
        Map<String, Object> cadastro = Map.of("nome", "Caio", "email", "caio@exemplo.test", "senha", SENHA);
        limitar(DataSize.ofBytes(1), DataSize.ofMegabytes(900));

        assertThat(executar(requisicao(POST, CONTAS, tokenAna, conta("Banco"))).getStatus()).isEqualTo(503);
        MockHttpServletResponse recusado = executar(requisicao(POST, "/api/auth/cadastro", null, cadastro));
        assertThat(recusado.getStatus()).isEqualTo(503);
        assertThat(corpo(recusado)).contains("Acabou o espaço reservado para quem tem cadastro.")
                .doesNotContain("demonstração");
        assertThat(executar(requisicao(POST, "/api/auth/cadastro", visitante, cadastro)).getStatus())
                .as("com token de visitante").isEqualTo(503);
        MockHttpServletResponse criada = executar(requisicao(POST, CONTAS, visitante, conta("Banco")));
        assertThat(criada.getStatus()).isEqualTo(201);
        assertThat(importar(idDe(criada), visitante).getStatus()).isEqualTo(201);

        limitar(DataSize.ofMegabytes(900), DataSize.ofBytes(1));
        assertThat(executar(requisicao(POST, CONTAS, tokenAna, conta("Banco"))).getStatus()).isEqualTo(201);
        MockHttpServletResponse semEspaco = importar(idDe(criada), visitante);
        assertThat(semEspaco.getStatus()).isEqualTo(503);
        assertThat(corpo(semEspaco)).contains("A demonstração está sem espaço para novos dados.");
    }

    @Test
    void deveRecusarSoAEdicaoDePerfilQueCresceComOBancoCheio() throws Exception {
        String rota = PERFIS + "/" + novoPerfil(ana, "Banco");
        Map<String, Object> maior = campos("nome", "Banco", "layout", layout(),
                "cabecalho", List.of("data", "descricao", "x".repeat(255)));
        assertThat(executar(requisicao(PUT, rota, tokenAna, perfil("Banco", layout()))).getStatus()).isEqualTo(200);
        limitar(DataSize.ofBytes(1), DataSize.ofMegabytes(900));

        assertThat(executar(requisicao(PUT, rota, tokenAna, perfil("Outro", layout()))).getStatus()).isEqualTo(200);
        assertThat(executar(requisicao(PUT, rota, tokenAna, maior)).getStatus()).isEqualTo(503);
        limitar(DataSize.ofMegabytes(900), DataSize.ofBytes(1));
        assertThat(executar(requisicao(PUT, rota, tokenAna, maior)).getStatus()).isEqualTo(200);
    }

    /** Uma letra coreana ocupa 3 bytes, e 9 na forma normalizada. A quantidade de letras não muda. */
    @Test
    void deveMedirEmBytesOTextoQueCresce() throws Exception {
        long mercado = novaCategoria(ana, "Mercado");
        String transacao = TRANSACOES + "/" + novaTransacao(ana, novaConta(ana, "Banco"), "aaaa", null, false);
        String rota = PERFIS + "/" + novoPerfil(ana, "aaaa");
        limitarA(DataSize.ofBytes(1));

        assertThat(alterar(transacao, campos("descricao", "각각각각"))).isEqualTo(503);
        // Os dois têm 3 bytes, mas a forma normalizada de "ßa" é "SSA", um a mais que a de "éa".
        assertThat(alterar(transacao, campos("descricao", "éa"))).isEqualTo(200);
        assertThat(alterar(transacao, campos("descricao", "ßa"))).isEqualTo(503);
        assertThat(alterar(transacao, campos("descricao", "éa", "categoriaId", mercado))).isEqualTo(200);
        assertThat(alterar(transacao, campos("descricao", "a", "categoriaId", mercado))).isEqualTo(200);

        assertThat(alterar(rota, perfil("각각각각", layout()))).isEqualTo(503);
        assertThat(alterar(rota, campos("nome", "aaaa", "layout", layout(),
                "cabecalho", List.of("각각각각", "descricao", "valor")))).isEqualTo(503);
        assertThat(alterar(rota, perfil("bbbb", layout()))).isEqualTo(200);

        limitarA(DataSize.ofMegabytes(900));
        assertThat(alterar(transacao, campos("descricao", "각각각각"))).isEqualTo(200);
        limitarA(DataSize.ofBytes(1));
        assertThat(alterar(transacao, campos("descricao", "각각각"))).as("menor").isEqualTo(200);
        assertThat(alterar(transacao, campos("descricao", "aaaaaaaa"))).as("mais letras, menos bytes").isEqualTo(200);
    }

    private int alterar(String rota, Map<String, Object> pedido) throws Exception {
        return executar(requisicao(PUT, rota, tokenAna, pedido)).getStatus();
    }

    private MockHttpServletResponse importar(long conta, String token) throws Exception {
        return enviarArquivo(IMPORTACOES, extrato("10/03/2031;Pix;1,00"),
                campos("contaId", conta, "layout", layout()), token);
    }

    private static Map<String, Object> conta(String nome) {
        return campos("nome", nome, "tipo", "CORRENTE");
    }

    @Test
    void deveGuardarAMedidaPor30SegundosMasMedirSempreNaImportacao() {
        espaco.conferir(false);

        Object primeira = ReflectionTestUtils.getField(espaco, "ultima");

        relogio.avancar(Duration.ofSeconds(29));
        espaco.conferir(false);
        assertThat(ReflectionTestUtils.getField(espaco, "ultima")).isSameAs(primeira);
        espaco.conferirAgora(false);
        Object segunda = ReflectionTestUtils.getField(espaco, "ultima");
        assertThat(segunda).isNotSameAs(primeira);
        relogio.avancar(Duration.ofSeconds(30));
        espaco.conferir(false);
        assertThat(ReflectionTestUtils.getField(espaco, "ultima")).isNotSameAs(segunda);

        assertThatCode(() -> espaco.conferir(false)).doesNotThrowAnyException();
        limitarA(DataSize.ofBytes(1));
        assertThatThrownBy(() -> espaco.conferirAgora(false)).isInstanceOf(ServicoOcupadoException.class);
    }
}
