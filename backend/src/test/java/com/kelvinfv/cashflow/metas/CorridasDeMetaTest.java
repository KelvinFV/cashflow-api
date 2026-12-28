package com.kelvinfv.cashflow.metas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import com.kelvinfv.cashflow.apoio.TesteDoPainel;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** Metas alteradas, excluídas e criadas ao mesmo tempo, com a ordem forçada. */
class CorridasDeMetaTest extends TesteDoPainel {

    @Autowired
    private MetaService metas;

    private long viagem;

    @BeforeEach
    void criarMeta() {
        viagem = novaMeta(ana, "Viagem", 100, 0, DIA);
    }

    @Test
    void deveDevolver409AoAlterarAQueAcabouDeSerExcluida() throws Exception {
        problema(disputar(() -> metas.excluir(viagem, ana.getId()), () -> alterar("Praia")), 409,
                "O registro foi alterado ou excluído por outra operação. Recarregue e tente de novo.");
        problema(alterar("Praia"), 404, "Meta não encontrada.");
        assertThat(contar("metas")).isZero();
    }

    @Test
    void deveExcluirAQueAcabouDeSerAlterada() throws Exception {
        assertThat(disputar(() -> alterarPeloService("Praia"), this::excluir).getStatus()).isEqualTo(204);
        assertThat(contar("metas")).isZero();
    }

    @Test
    void deveDevolver404NaSegundaDeDuasExclusoes() throws Exception {
        problema(disputar(() -> metas.excluir(viagem, ana.getId()), this::excluir), 404, "Meta não encontrada.");
    }

    @Test
    void deveFicarComAUltimaDeDuasAlteracoes() throws Exception {
        assertThat(disputar(() -> alterarPeloService("Praia"), () -> alterar("Serra")).getStatus()).isEqualTo(200);
        assertThat(linha("metas", viagem)).containsEntry("nome", "Serra");
    }

    @Test
    void deveCriarSoAsQueCabemComOitoPedidosAoMesmoTempo() throws Exception {
        for (int i = 0; i < 44; i++) {
            novaMeta(ana, "Meta " + i, 100, 0, DIA);
        }

        List<Integer> status = statusEmParalelo(8, () -> criar(tokenAna).getStatus());

        assertThat(status).containsExactly(201, 201, 201, 201, 201, 409, 409, 409);
        assertThat(contar("metas")).isEqualTo(50);
    }

    /** Enquanto a exclusão não é confirmada, a vaga ainda está ocupada. */
    @Test
    void deveLiberarAVagaSoDepoisDeConfirmarAExclusao() throws Exception {
        for (int i = 0; i < 49; i++) {
            novaMeta(ana, "Meta " + i, 100, 0, DIA);
        }

        assertThat(responderDurante(() -> metas.excluir(viagem, ana.getId()), () -> criar(tokenAna)).getStatus())
                .isEqualTo(409);
        assertThat(criar(tokenAna).getStatus()).isEqualTo(201);
    }

    /** O bloqueio é só do próprio usuário, e não atrapalha quem apenas o referencia por uma FK. */
    @Test
    void naoDeveSegurarOutroUsuarioNemOutrasGravacoes() throws Exception {
        MetaRequest nova = new MetaRequest("Nova", 100L, 0L, DIA);

        assertThat(responderDurante(() -> metas.criar(nova, ana.getId()), () -> criar(tokenBia)).getStatus())
                .isEqualTo(201);
        assertThat(responderDurante(() -> metas.criar(nova, ana.getId()),
                () -> pedir(POST, TRANSACOES, campos("contaId", conta, "data", "2031-03-10", "descricao", "Feira",
                        "valorCentavos", -1, "categoriaId", mercado))).getStatus()).isEqualTo(201);
    }

    /** O orçamento e a conta também têm teto e usam o mesmo bloqueio: esperam a meta ser gravada, e são criados. */
    @Test
    void deveCriarOrcamentoEContaDepoisDeEsperarACriacaoDaMeta() throws Exception {
        assertThat(disputar(() -> metas.criar(new MetaRequest("Outra", 100L, 0L, DIA), ana.getId()),
                () -> pedir(POST, CONTAS, campos("nome", "Outra", "tipo", "CORRENTE"))).getStatus()).isEqualTo(201);
        assertThat(disputar(() -> metas.criar(new MetaRequest("Nova", 100L, 0L, DIA), ana.getId()),
                () -> pedir(POST, ORCAMENTOS, campos("mes", "2031-03", "categoriaId", mercado,
                        "limiteCentavos", 1))).getStatus()).isEqualTo(201);
    }

    private MockHttpServletResponse criar(String token) throws Exception {
        return executar(requisicao(POST, METAS, token, meta("Nova")));
    }

    private MockHttpServletResponse alterar(String nome) throws Exception {
        return pedir(PUT, METAS + "/" + viagem, meta(nome));
    }

    private void alterarPeloService(String nome) {
        metas.alterar(viagem, new MetaRequest(nome, 100L, 50L, DIA), ana.getId());
    }

    private MockHttpServletResponse excluir() throws Exception {
        return pedir(DELETE, METAS + "/" + viagem, null);
    }

    private static Map<String, Object> meta(String nome) {
        return campos("nome", nome, "valorAlvoCentavos", 100, "valorGuardadoCentavos", 10, "prazo", "2031-06-30");
    }
}
