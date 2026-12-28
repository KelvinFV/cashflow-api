package com.kelvinfv.cashflow.categorias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

class TetoDeCategoriasTest extends TesteDoPainel {

    private static final String NO_TETO =
            "Você já tem 100 categorias, o máximo permitido. Exclua uma para criar outra.";

    @Autowired
    private CategoriaService categorias;

    @Test
    void deveCriarSoAteOTeto() throws Exception {
        encherAte(99);
        assertThat(criar("Última", tokenAna).getStatus()).isEqualTo(201);

        problema(criar("A mais", tokenAna), 409, NO_TETO);
        assertThat(quantas()).isEqualTo(100);

        assertThat(criar("A mais", tokenBia).getStatus()).isEqualTo(201);
        assertThat(pedir(PUT, CATEGORIAS + "/" + lazer, campos("nome", "Passeio")).getStatus()).isEqualTo(200);
        assertThat(pedir(DELETE, CATEGORIAS + "/" + lazer, null).getStatus()).isEqualTo(204);
        assertThat(criar("A mais", tokenAna).getStatus()).isEqualTo(201);
    }

    @Test
    void deveCriarSoAsQueCabemComOitoPedidosAoMesmoTempo() throws Exception {
        encherAte(97);
        AtomicInteger vez = new AtomicInteger();

        List<Integer> status = statusEmParalelo(8,
                () -> criar("Nova " + vez.getAndIncrement(), tokenAna).getStatus());

        assertThat(status).containsExactly(201, 201, 201, 409, 409, 409, 409, 409);
        assertThat(quantas()).isEqualTo(100);
    }

    /** O bloqueio do usuário não atrapalha quem trabalha com as outras categorias dele. */
    @Test
    void naoDeveSegurarAsOutrasOperacoes() throws Exception {
        novaRegra(ana, "feira", mercado, 1);

        MockHttpServletResponse exclusao = responderDurante(() -> criarPeloService("Um"),
                () -> pedir(DELETE, CATEGORIAS + "/" + lazer, null));
        MockHttpServletResponse reaplicacao = responderDurante(() -> criarPeloService("Dois"),
                () -> pedir(POST, REGRAS + "/reaplicar", null));
        MockHttpServletResponse importacao = responderDurante(() -> criarPeloService("Três"),
                () -> enviarArquivo(IMPORTACOES, extrato("10/03/2031;Feira;-10,00"),
                        campos("contaId", conta, "layout", layout()), tokenAna));
        MockHttpServletResponse deOutroUsuario = responderDurante(() -> criarPeloService("Quatro"),
                () -> criar("Quatro", tokenBia));

        assertThat(exclusao.getStatus()).isEqualTo(204);
        assertThat(reaplicacao.getStatus()).isEqualTo(200);
        assertThat(importacao.getStatus()).as(corpo(importacao)).isEqualTo(201);
        assertThat(deOutroUsuario.getStatus()).isEqualTo(201);
    }

    private void encherAte(int total) {
        jdbc.update("insert into categorias (usuario_id, nome, criado_em) "
                + "select ?, 'Categoria ' || n, now() from generate_series(1, ?) as n", ana.getId(), total - quantas());
        assertThat(quantas()).isEqualTo(total);
    }

    private int quantas() {
        return jdbc.queryForObject("select count(*) from categorias where usuario_id = ?", Integer.class, ana.getId());
    }

    private MockHttpServletResponse criar(String nome, String token) throws Exception {
        return executar(requisicao(POST, CATEGORIAS, token, campos("nome", nome)));
    }

    private void criarPeloService(String nome) {
        categorias.criar(new CategoriaRequest(nome), ana.getId());
    }
}
