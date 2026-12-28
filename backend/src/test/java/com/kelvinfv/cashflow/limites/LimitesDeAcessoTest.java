package com.kelvinfv.cashflow.limites;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kelvinfv.cashflow.apoio.RelogioAjustavel;
import com.kelvinfv.cashflow.comum.MuitasTentativasException;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;

/** Por e-mail 2, por IP 4, global 6 e por usuário 5, em 10 minutos. */
class LimitesDeAcessoTest {

    private static final Origem CASA = new Origem("203.0.113.5", false);
    private static final Origem RUA = new Origem("198.51.100.7", false);
    private static final Origem PROXY = new Origem("10.0.0.9", true);

    private final RelogioAjustavel relogio = new RelogioAjustavel();
    private LimitesDeAcesso limites = criar(4);

    @Test
    void deveBloquearSoOEmailNaquelaOrigemELiberarQuandoAJanelaAcaba() {
        errar("ana", CASA);
        errar("ana", CASA);
        relogio.avancar(Duration.ofMinutes(9));

        bloqueado("ana", CASA, 60);
        // Quem só sabe o e-mail não consegue bloquear a dona dele, que entra de outro endereço.
        acertar("ana", RUA);
        acertar("bia", CASA);
        relogio.avancar(Duration.ofMinutes(1));
        acertar("ana", CASA);
    }

    @Test
    void naoDeveContarLoginCertoNemErroDoServidorComoSenhaErrada() {
        limites = criar(100);
        for (int i = 0; i < 20; i++) {
            acertar("ana", CASA);
            assertThatThrownBy(() -> limites.login("ana", CASA, () -> {
                throw new IllegalStateException("banco fora do ar");
            })).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void deveLimitarPorIpEmContasDiferentesSemTetoGlobal() {
        for (int i = 0; i < 4; i++) {
            errar("pessoa" + i, CASA);
        }
        bloqueado("outra", CASA, 600);
        for (int i = 0; i < 4; i++) {
            errar("pessoa" + i, RUA);
        }
        acertar("c", new Origem("192.0.2.1", false));
    }

    /** O login certo também gasta BCrypt. */
    @Test
    void deveContarTodosOsLoginsDoMesmoIp() {
        for (int i = 0; i < 4; i++) {
            acertar("ana", CASA);
        }
        bloqueado("ana", CASA, 600);
        acertar("ana", RUA);
    }

    /** Quem tem um /48 inteiro troca de /64 à vontade, mas para no triplo do limite. */
    @Test
    void deveLimitarTambemARedeIpv6() {
        for (int i = 0; i < 12; i++) {
            acertar("ana", new Origem("prefixo" + i, "rede", false));
        }
        bloqueado("ana", new Origem("outro", "rede", false), 600);
        acertar("ana", new Origem("outro", "outra rede", false));
    }

    /** O /48 tem limite próprio, menor que o triplo: senão, uma rede sozinha gastaria o teto global de todos. */
    @Test
    void deveLimitarOsVisitantesDeUmaRedeIpv6SemFecharADemoParaAsOutras() {
        for (int i = 0; i < 3; i++) {
            limites.visitante(new Origem("prefixo" + i, "rede", false));
        }
        assertThatThrownBy(() -> limites.visitante(new Origem("outro", "rede", false)))
                .isInstanceOf(MuitasTentativasException.class);
        for (int i = 0; i < 27; i++) {
            limites.visitante(new Origem("casa" + i, null, false));
        }
        assertThatThrownBy(() -> limites.visitante(PROXY)).as("o global").isInstanceOf(MuitasTentativasException.class);
    }

    @Test
    void deveLimitarOsPedidosDeCadaUsuario() {
        for (int i = 0; i < 5; i++) {
            limites.usuario(1L);
        }
        assertThatThrownBy(() -> limites.usuario(1L)).isInstanceOf(MuitasTentativasException.class);
        assertThatCode(() -> limites.usuario(2L)).doesNotThrowAnyException();
        relogio.avancar(Duration.ofMinutes(10));
        assertThatCode(() -> limites.usuario(1L)).doesNotThrowAnyException();
    }

    /** Se só dá para ver o endereço do proxy, a pessoa que erra a senha não pode bloquear as outras. */
    @Test
    void deveUsarSoOTetoGlobalQuandoAOrigemECompartilhada() {
        for (int i = 0; i < 5; i++) {
            errar("ana", PROXY);
        }
        acertar("ana", PROXY);
        errar("ana", PROXY);
        bloqueado("ana", PROXY, 600);
    }

    @Test
    void naoDeveChegarAoLoginQuandoBloqueadoNemComPedidosSimultaneos() {
        AtomicInteger calculos = new AtomicInteger();
        try (ExecutorService executor = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 20; i++) {
                executor.submit(() -> limites.login("ana", CASA, () -> {
                    calculos.incrementAndGet();
                    throw new BadCredentialsException("errada");
                }));
            }
        }
        assertThat(calculos).hasValue(2);
    }

    @Test
    void deveLimitarCadastroEVisitanteSeparados() {
        limites.cadastro(CASA);
        limites.cadastro(CASA);
        assertThatThrownBy(() -> limites.cadastro(CASA)).isInstanceOf(MuitasTentativasException.class);
        limites.visitante(CASA);
        limites.visitante(RUA);
        limites.visitante(CASA);
        assertThatThrownBy(() -> limites.visitante(CASA)).isInstanceOf(MuitasTentativasException.class);
        assertThatCode(() -> limites.cadastro(RUA)).doesNotThrowAnyException();
    }

    @Test
    void deveManterOMapaComTamanhoMaximoEEsquecerOQueVenceu() {
        Contador contador = new Contador(limite(1));
        Instant agora = relogio.instant();
        for (int i = 0; i < Contador.MAXIMO_DE_CHAVES + 10; i++) {
            contador.somar("chave" + i, agora);
        }
        assertThat(contador.chaves()).isEqualTo(Contador.MAXIMO_DE_CHAVES);

        assertThat(contador.espera("nova", agora.plus(Duration.ofMinutes(10)))).isZero();
        assertThat(contador.chaves()).isZero();
    }

    private void errar(String email, Origem origem) {
        assertThatThrownBy(() -> limites.login(email, origem, () -> {
            throw new BadCredentialsException("errada");
        })).isInstanceOf(BadCredentialsException.class);
    }

    private void acertar(String email, Origem origem) {
        assertThat(limites.login(email, origem, () -> "token")).isEqualTo("token");
    }

    private void bloqueado(String email, Origem origem, long segundos) {
        assertThatThrownBy(() -> limites.login(email, origem, () -> {
            throw new AssertionError("não deveria tentar");
        })).isInstanceOfSatisfying(MuitasTentativasException.class,
                erro -> assertThat(erro.getSegundos()).isEqualTo(segundos));
    }

    private LimitesDeAcesso criar(int porIp) {
        return new LimitesDeAcesso(new LimitesProperties("",
                new LimitesProperties.Login(limite(2), limite(porIp), limite(6)),
                new LimitesProperties.PorIp(limite(2), limite(3)),
                new LimitesProperties.Visitante(limite(2), limite(3), limite(30)), limite(5)), relogio);
    }

    private static Limite limite(int maximo) {
        return new Limite(maximo, Duration.ofMinutes(10));
    }
}
