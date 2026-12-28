package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.auth.Usuario;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.support.SimpleTriggerContext;

class LimpezaTest extends TesteDaDemo {

    @Autowired
    private LimpezaDeVisitantes limpeza;

    @Autowired
    private ScheduledTaskHolder agendamentos;

    @Autowired
    private ConfigurableApplicationContext contexto;

    /** A lista vem do banco: uma tabela nova com dados do usuário faz o teste falhar até entrar na limpeza. */
    @Test
    void deveApagarOVisitanteDeTodasAsTabelasENadaDosOutros() throws Exception {
        List<String> tabelas = jdbc.queryForList("select table_name from information_schema.columns "
                + "where table_schema = 'public' and column_name = 'usuario_id' order by 1", String.class);
        assertThat(tabelas).hasSize(7);
        encherTodasAsTabelas(ana);
        // Parece um visitante em tudo, menos na marca, e é antigo.
        Usuario parecido = usuarios.saveAndFlush(new Usuario("Visitante", "visitante-1@demo.invalid", "!",
                Instant.parse("2020-01-01T00:00:00Z")));
        encherTodasAsTabelas(parecido);
        List<String> dosOutros = fotografiaDoBanco();
        Sessao visitante = novaSessao();
        novoPerfil(usuarios.findById(visitante.id()).orElseThrow(), "Banco");
        for (String tabela : tabelas) {
            assertThat(linhasDe(tabela, visitante.id())).as(tabela).isPositive();
        }

        relogio.avancar(ATE_VENCER);
        assertThat(limpeza.limpar()).isEqualTo(1);

        assertThat(fotografiaDoBanco()).isEqualTo(dosOutros);
        relogio.avancar(Duration.ofDays(3650));
        assertThat(limpeza.limpar()).isZero();
        assertThat(fotografiaDoBanco()).isEqualTo(dosOutros);
    }

    @Test
    void naoDeveApagarQuemAindaTemTokenValidoNemComADemoCheia() throws Exception {
        List<Usuario> antigos = novosVisitantes(40);
        relogio.avancar(ATE_VENCER);
        Sessao ativo = novaSessao();
        novosVisitantes(48);

        assertThat(entrar().getStatus()).isEqualTo(201);

        assertThat(visitantes()).isEqualTo(50);
        assertThat(executar(requisicao(GET, "/api/auth/eu", ativo.token())).getStatus()).isEqualTo(200);
        assertThat(usuarios.findAllById(antigos.stream().map(Usuario::getId).toList())).isEmpty();
    }

    /** A gravação da conta segura o visitante, e a limpeza não espera por ele: deixa para a próxima vez. */
    @Test
    void devePularOVisitanteComPedidoEmAndamento() throws Exception {
        List<Usuario> vencidos = novosVisitantes(2);
        relogio.avancar(ATE_VENCER);
        AtomicInteger apagados = new AtomicInteger();

        responderDurante(() -> novaConta(vencidos.getFirst(), "Em andamento"), () -> limparEContar(apagados));

        assertThat(apagados).hasValue(1);
        assertThat(usuarios.existsById(vencidos.getFirst().getId())).isTrue();
        assertThat(limpeza.limpar()).isEqualTo(1);
        assertThat(visitantes()).isZero();
        assertThat(contar("contas")).isZero();
    }

    /**
     * Um lançamento sem categoria só segura a conta, e um orçamento, só a categoria. Nos dois casos a limpeza espera e
     * apaga também o que acabou de ser gravado.
     */
    @ParameterizedTest
    @ValueSource(strings = {"transacoes", "orcamentos"})
    void deveEsperarAGravacaoEmAndamentoEApagarOQueElaGravou(String tabela) throws Exception {
        Usuario vencido = novosVisitantes(1).getFirst();
        long conta = novaConta(vencido, "Banco");
        long categoria = novaCategoria(vencido, "Mercado");
        relogio.avancar(ATE_VENCER);
        AtomicInteger apagados = new AtomicInteger();

        disputar(() -> {
            if (tabela.equals("transacoes")) {
                novaTransacao(vencido, conta, "Em andamento", null, false);
            } else {
                novoOrcamento(vencido, categoria, DIA.withDayOfMonth(1), 5000);
            }
        }, () -> limparEContar(apagados));

        assertThat(apagados).hasValue(1);
        assertThat(contar(tabela)).isZero();
        assertThat(visitantes()).isZero();
    }

    /** O contrário: o pedido chega com a limpeza no meio. Não pode dar 500 nem deixar dados sem dono. */
    @Test
    void deveRecusarSemErroInternoOPedidoQuePerdeParaALimpeza() throws Exception {
        List<String> semVisitantes = fotografiaDoBanco();
        for (String rota : List.of(CONTAS, CATEGORIAS, METAS, PERFIS, TRANSACOES, REGRAS, ORCAMENTOS, IMPORTACOES)) {
            Usuario vencido = usuarios.saveAndFlush(Usuario.visitante(relogio.instant().minus(ATE_VENCER)));
            long conta = novaConta(vencido, "Banco");
            long categoria = novaCategoria(vencido, "Mercado");
            String token = tokenDe(vencido);

            MockHttpServletResponse resposta = disputar(limpeza::limpar, () -> criar(rota, conta, categoria, token));

            assertThat(resposta.getStatus()).as("%s %s", rota, corpo(resposta)).isIn(401, 404);
            assertThat(fotografiaDoBanco()).as(rota).isEqualTo(semVisitantes);
        }
    }

    @Test
    void naoDeveGravarNadaComOTokenDeUmVisitanteApagado() throws Exception {
        Sessao visitante = novaSessao();
        long conta = idDe(CONTAS, visitante);
        long categoria = idDe(CATEGORIAS, visitante);
        long meta = idDe(METAS, visitante);
        // Mais antigo que o próprio token, que continua valendo.
        jdbc.update("update usuarios set criado_em = criado_em - interval '1 day' where id = ?", visitante.id());
        assertThat(limpeza.limpar()).isEqualTo(1);
        List<String> antes = fotografiaDoBanco();

        assertThat(executar(requisicao(GET, "/api/auth/eu", visitante.token())).getStatus()).isEqualTo(401);
        for (String rota : List.of(CONTAS, CATEGORIAS, METAS, PERFIS, TRANSACOES, REGRAS, ORCAMENTOS, IMPORTACOES)) {
            assertThat(criar(rota, conta, categoria, visitante.token()).getStatus()).as(rota).isEqualTo(401);
        }
        for (String rota : List.of(CONTAS + "/" + conta, CATEGORIAS + "/" + categoria, METAS + "/" + meta)) {
            for (HttpMethod metodo : List.of(GET, DELETE)) {
                assertThat(executar(requisicao(metodo, rota, visitante.token())).getStatus()).as(rota)
                        .isEqualTo(401);
            }
        }
        assertThat(fotografiaDoBanco()).isEqualTo(antes);
    }

    /** O segundo lote falha: o primeiro continua apagado, e a limpeza seguinte termina o serviço. */
    @Test
    void deveManterOsLotesProntosQuandoUmFalha() throws Exception {
        List<Usuario> vencidos = novosVisitantes(45);
        long preso = novaConta(vencidos.get(30), "Presa");
        relogio.avancar(ATE_VENCER);

        comEsperaCurta(() -> responderDurante(
                () -> jdbc.queryForList("select id from contas where id = ? for update", preso), () -> {
                    assertThatThrownBy(limpeza::limpar).isInstanceOf(PessimisticLockingFailureException.class);
                    return new MockHttpServletResponse();
                }));

        assertThat(visitantes()).isEqualTo(25);
        assertThat(limpeza.limpar()).isEqualTo(25);
        assertThat(contar("usuarios")).isEqualTo(2);
    }

    /** O mesmo evento da subida de verdade, com a tabela presa: a falha fica no log e a API segue no ar. */
    @Test
    void deveLimparAoSubirENaoImpedirASubidaQuandoFalha() throws Exception {
        novosVisitantes(3);
        relogio.avancar(ATE_VENCER);

        comEsperaCurta(() -> responderDurante(() -> jdbc.execute("lock table contas in access exclusive mode"), () -> {
            avisarQueSubiu();
            return new MockHttpServletResponse();
        }));
        assertThat(visitantes()).isEqualTo(3);
        assertThat(executar(requisicao(GET, "/api/saude", null)).getStatus()).isEqualTo(200);

        avisarQueSubiu();
        assertThat(visitantes()).isZero();
    }

    /** 3h em São Paulo são 6h em UTC. O horário do servidor não pode mudar isso. */
    @Test
    void deveRodarTodoDiaAs3hDeSaoPaulo() {
        List<CronTask> tarefas = agendamentos.getScheduledTasks().stream()
                .map(agendada -> agendada.getTask()).filter(CronTask.class::isInstance).map(CronTask.class::cast)
                .toList();
        assertThat(tarefas).hasSize(1);
        assertThat(agendamentos.getScheduledTasks()).hasSize(1);
        assertThat(tarefas.getFirst().toString()).contains("LimpezaDeVisitantes.limparSemFalhar");

        assertThat(proxima(tarefas.getFirst(), "2031-03-10T05:59:59Z")).isEqualTo("2031-03-10T06:00:00Z");
        assertThat(proxima(tarefas.getFirst(), "2031-03-10T06:00:00Z")).isEqualTo("2031-03-11T06:00:00Z");
        assertThat(proxima(tarefas.getFirst(), "2031-12-31T12:00:00Z")).isEqualTo("2032-01-01T06:00:00Z");
    }

    /** Oito entradas e duas limpezas com a demo cheia de vencidos. Um 503 passageiro é aceito; passar do teto ou dar erro, não. */
    @Test
    void deveManterOTetoComLimpezaECriacaoAoMesmoTempo() throws Exception {
        novosVisitantes(GravacaoDoVisitante.MAXIMO_DE_VISITANTES);
        relogio.avancar(ATE_VENCER);
        AtomicInteger ordem = new AtomicInteger();

        List<Integer> status = statusEmParalelo(10, () -> {
            if (ordem.getAndIncrement() % 5 == 0) {
                limpeza.limpar();
                return 0;
            }
            return entrar().getStatus();
        });

        assertThat(status).contains(201).allMatch(codigo -> List.of(0, 201, 503).contains(codigo));
        limpeza.limpar();
        int entraram = Collections.frequency(status, 201);
        assertThat(visitantes()).as("só quem recebeu 201 existe").isEqualTo(entraram);
        assertThat(jdbc.queryForObject("select count(distinct usuario_id) from transacoes", Long.class))
                .isEqualTo(entraram);
        assertThat(entrar().getStatus()).isEqualTo(201);
    }

    private MockHttpServletResponse limparEContar(AtomicInteger apagados) {
        apagados.set(limpeza.limpar());
        return new MockHttpServletResponse();
    }

    private void avisarQueSubiu() {
        contexto.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0], contexto,
                Duration.ZERO));
    }

    private static String proxima(CronTask tarefa, String agora) {
        Clock parado = Clock.fixed(Instant.parse(agora), ZoneOffset.UTC);
        return tarefa.getTrigger().nextExecution(new SimpleTriggerContext(parado)).toString();
    }

    private void encherTodasAsTabelas(Usuario dono) {
        long conta = novaConta(dono, "Banco");
        long categoria = novaCategoria(dono, "Mercado");
        novaRegra(dono, "feira", categoria, 1);
        novaTransacao(dono, conta, "Feira", categoria, false);
        novoPerfil(dono, "Banco");
        novoOrcamento(dono, categoria, DIA.withDayOfMonth(1), 5000);
        novaMeta(dono, "Reserva", 10_000, 0, DIA);
    }

    private long linhasDe(String tabela, long usuario) {
        return jdbc.queryForObject("select count(*) from " + tabela + " where usuario_id = ?", Long.class, usuario);
    }

    private long idDe(String rota, Sessao visitante) throws Exception {
        return JsonPath.<Number>read(ler(rota, visitante.token()), "$[0].id").longValue();
    }

    private MockHttpServletResponse criar(String rota, long conta, long categoria, String token) throws Exception {
        Map<String, Object> corpo = switch (rota) {
            case CONTAS -> campos("nome", "Nova", "tipo", "CORRENTE");
            case CATEGORIAS -> campos("nome", "Nova");
            case METAS -> campos("nome", "Nova", "valorAlvoCentavos", 1, "valorGuardadoCentavos", 0,
                    "prazo", "2031-12-31");
            case PERFIS -> perfil("Novo", layout());
            case TRANSACOES -> campos("contaId", conta, "data", "2031-03-10", "descricao", "Pix", "valorCentavos", 1);
            case REGRAS -> campos("texto", "pix", "prioridade", 1, "categoriaId", categoria);
            case ORCAMENTOS -> campos("mes", "2031-03", "categoriaId", categoria, "limiteCentavos", 1);
            default -> campos("contaId", conta, "layout", layout());
        };
        return rota.equals(IMPORTACOES)
                ? enviarArquivo(rota, extrato("10/03/2031;Pix;1,00"), corpo, token)
                : executar(requisicao(POST, rota, token, corpo));
    }
}
