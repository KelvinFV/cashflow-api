package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.auth.Usuario;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** A saída do visitante, e quem perde o lugar com a demo cheia. */
class SaidaEVagasTest extends TesteDaDemo {

    @Test
    void deveApagarOVisitanteQueSaiEMaisNada() throws Exception {
        Sessao fica = novaSessao();
        List<String> semOOutro = fotografiaDoBanco();
        Sessao sai = novaSessao();

        assertThat(sair(sai.token()).getStatus()).isEqualTo(204);

        assertThat(fotografiaDoBanco()).isEqualTo(semOOutro);
        assertThat(sair(sai.token()).getStatus()).as("de novo").isEqualTo(401);
        for (String rota : List.of(CONTAS, TRANSACOES, METAS, RELATORIOS + "/resumo?mes=2031-03", "/api/nada")) {
            MockHttpServletResponse resposta = executar(requisicao(GET, rota, sai.token()));
            assertThat(resposta.getStatus()).as(rota).isEqualTo(401);
            assertThat(resposta.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
        }
        assertThat(executar(requisicao(GET, CONTAS, fica.token())).getStatus()).isEqualTo(200);
    }

    @Test
    void naoDeveApagarQuemTemCadastroNemAceitarSemToken() throws Exception {
        novaConta(ana, "Banco");
        List<String> antes = fotografiaDoBanco();

        assertThat(sair(tokenAna).getStatus()).isEqualTo(404);
        assertThat(sair(null).getStatus()).isEqualTo(401);

        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** O pedido que já passou pela conferência do token espera a saída, e não grava nada sem dono. */
    @Test
    void naoDeveDarErroInternoQuandoAlgoEstaSendoGravadoNaSaida() throws Exception {
        List<String> antes = fotografiaDoBanco();
        Usuario dono = novosVisitantes(1).getFirst();
        String token = tokenDe(dono);

        MockHttpServletResponse criacao = disputar(() -> apagarDireto(token),
                () -> executar(requisicao(POST, CONTAS, token, campos("nome", "Nova", "tipo", "CORRENTE"))));

        assertThat(criacao.getStatus()).as(corpo(criacao)).isIn(401, 404);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** O contrário: a saída espera a gravação e leva junto o que ela gravou. Duas saídas juntas dão 204 e 401. */
    @Test
    void deveEsperarAGravacaoEmAndamento() throws Exception {
        List<String> antes = fotografiaDoBanco();
        Usuario dono = novosVisitantes(1).getFirst();
        String token = tokenDe(dono);
        assertThat(disputar(() -> novaConta(dono, "Em andamento"), () -> sair(token)).getStatus()).isEqualTo(204);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);

        String outro = novaSessao().token();
        assertThat(statusEmParalelo(4, () -> sair(outro).getStatus())).containsExactly(204, 401, 401, 401);
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** As duas operações mexem na categoria e na transação. Em ordens contrárias, uma delas cairia por deadlock. */
    @Test
    void deveSairEnquantoCategorizaUmaTransacao() throws Exception {
        List<String> antes = fotografiaDoBanco();
        for (int i = 0; i < 10; i++) {
            Usuario dono = novosVisitantes(1).getFirst();
            String token = tokenDe(dono);
            long categoria = novaCategoria(dono, "Mercado");
            long id = novaTransacao(dono, novaConta(dono, "Banco"), "Feira", null, false);
            AtomicInteger pedido = new AtomicInteger();

            List<Integer> status = statusEmParalelo(4, () -> pedido.getAndIncrement() == 0
                    ? sair(token).getStatus()
                    : executar(requisicao(PUT, TRANSACOES + "/" + id, token,
                            campos("descricao", "Feira", "categoriaId", categoria))).getStatus());

            assertThat(status).contains(204).isSubsetOf(200, 204, 401, 404);
            assertThat(fotografiaDoBanco()).isEqualTo(antes);
        }
    }

    @Test
    void deveDarOLugarDoMaisAntigoSoDepoisDe20Minutos() throws Exception {
        Sessao antigo = novaSessao();
        relogio.avancar(Duration.ofSeconds(1));
        novosVisitantes(49);
        relogio.avancar(Duration.ofMinutes(20).minusSeconds(2));
        assertThat(entrar().getStatus()).as("ninguém completou 20 minutos").isEqualTo(503);
        assertThat(visitantes()).isEqualTo(50);

        relogio.avancar(Duration.ofSeconds(2));
        assertThat(entrar().getStatus()).isEqualTo(201);

        assertThat(visitantes()).isEqualTo(50);
        assertThat(executar(requisicao(GET, "/api/auth/eu", antigo.token())).getStatus()).isEqualTo(401);
        assertThat(usuarios.existsById(ana.getId())).isTrue();
    }

    @Test
    void deveTirarUmParaCadaUmQueEntraAoMesmoTempo() throws Exception {
        List<Usuario> antigos = novosVisitantes(3);
        relogio.avancar(Duration.ofMinutes(21));
        novosVisitantes(47);

        List<Integer> status = statusEmParalelo(6, () -> entrar().getStatus());

        assertThat(Collections.frequency(status, 201)).isEqualTo(3);
        assertThat(Collections.frequency(status, 503)).isEqualTo(3);
        assertThat(visitantes()).isEqualTo(50);
        assertThat(usuarios.findAllById(antigos.stream().map(Usuario::getId).toList())).isEmpty();
    }

    /** A limpeza falha ao esperar pela conta presa. Isso não impede a entrada, e vencido não conta como lugar. */
    @Test
    void deveEntrarMesmoQuandoALimpezaNaoConsegueApagar() throws Exception {
        List<Usuario> vencidos = novosVisitantes(50);
        long presa = novaConta(vencidos.getFirst(), "Presa");
        relogio.avancar(ATE_VENCER);
        AtomicInteger status = new AtomicInteger();

        comEsperaCurta(() -> responderDurante(() -> jdbc.queryForList(
                "select id from contas where id = ? for update", presa), () -> {
                    MockHttpServletResponse resposta = entrar();
                    status.set(resposta.getStatus());
                    return resposta;
                }));

        assertThat(status).hasValue(201);
    }

    /** Apaga na transação do teste, como a saída faz, para o outro pedido chegar no meio. */
    private void apagarDireto(String token) {
        try {
            assertThat(sair(token).getStatus()).isEqualTo(204);
        } catch (Exception erro) {
            throw new AssertionError(erro);
        }
    }

    private MockHttpServletResponse sair(String token) throws Exception {
        return executar(requisicao(DELETE, VISITANTE, token));
    }
}
