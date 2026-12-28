package com.kelvinfv.cashflow.limites;

import com.kelvinfv.cashflow.comum.MuitasTentativasException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

/**
 * Limita as rotas que não exigem token e os pedidos de cada usuário. As contagens ficam na memória desta instância e
 * somem ao reiniciar.
 *
 * <p>O login é contado pelo par e-mail e origem, e nunca só pelo e-mail: senão, qualquer um bloquearia a conta de outra
 * pessoa errando a senha dela de propósito.
 */
@Component
@EnableConfigurationProperties(LimitesProperties.class)
public class LimitesDeAcesso {

    private static final String TODOS = "todos";

    private final Clock clock;
    private final Contador loginPorEmail;
    private final Contador loginGlobal;
    private final PorOrigem login;
    private final PorOrigem cadastro;
    private final Contador cadastroGlobal;
    private final PorOrigem visitante;
    private final Contador visitanteGlobal;
    private final Contador porUsuario;

    public LimitesDeAcesso(LimitesProperties limites, Clock clock) {
        this.clock = clock;
        this.loginPorEmail = new Contador(limites.login().porEmail());
        this.loginGlobal = new Contador(limites.login().global());
        this.login = new PorOrigem(limites.login().porIp());
        this.cadastro = new PorOrigem(limites.cadastro().porIp());
        this.cadastroGlobal = new Contador(limites.cadastro().global());
        this.visitante = new PorOrigem(limites.visitante().porIp(), limites.visitante().porRede());
        this.visitanteGlobal = new Contador(limites.visitante().global());
        this.porUsuario = new Contador(limites.porUsuario());
    }

    /**
     * São duas contas. A de senhas erradas é por e-mail e origem, ou global se a origem for compartilhada. A outra é de
     * todos os logins da origem, porque o certo também gasta BCrypt.
     *
     * <p>A tentativa é reservada antes, e a da primeira conta é devolvida se a senha não estava errada: se a contagem
     * viesse depois, vários logins simultâneos passariam do limite.
     */
    public <T> T login(String email, Origem origem, Supplier<T> entrar) {
        List<Chave> chaves = new ArrayList<>();
        chaves.add(origem.compartilhada()
                ? new Chave(loginGlobal, TODOS) : new Chave(loginPorEmail, origem.endereco() + " " + email));
        chaves.addAll(login.chaves(origem));
        Contador.Janela dasErradas = reservar(chaves).getFirst();
        boolean falhou = false;
        try {
            return entrar.get();
        } catch (BadCredentialsException erro) {
            falhou = true;
            throw erro;
        } finally {
            if (!falhou) {
                devolver(dasErradas);
            }
        }
    }

    /** Conta todo pedido, mesmo o recusado por e-mail repetido, que serviria para descobrir quem tem cadastro. */
    public void cadastro(Origem origem) {
        reservar(comGlobal(cadastro, cadastroGlobal, origem));
    }

    public void visitante(Origem origem) {
        reservar(comGlobal(visitante, visitanteGlobal, origem));
    }

    /** Qualquer pedido com token. */
    public void usuario(Long usuarioId) {
        reservar(List.of(new Chave(porUsuario, usuarioId.toString())));
    }

    /** Esquece todas as tentativas. Usado entre os testes, que saem todos do mesmo endereço. */
    public synchronized void zerar() {
        Stream.of(loginPorEmail, loginGlobal, cadastroGlobal, visitanteGlobal, porUsuario).forEach(Contador::zerar);
        Stream.of(login, cadastro, visitante).forEach(PorOrigem::zerar);
    }

    private static List<Chave> comGlobal(PorOrigem porOrigem, Contador global, Origem origem) {
        List<Chave> chaves = new ArrayList<>(porOrigem.chaves(origem));
        chaves.add(new Chave(global, TODOS));
        return chaves;
    }

    /** Ou conta em todos os limites, ou em nenhum: insistir durante o bloqueio não gasta o teto global dos outros. */
    private synchronized List<Contador.Janela> reservar(List<Chave> chaves) {
        Instant agora = clock.instant();
        Duration espera = chaves.stream()
                .map(chave -> chave.contador().espera(chave.valor(), agora))
                .max(Duration::compareTo).orElse(Duration.ZERO);
        if (espera.isPositive()) {
            throw new MuitasTentativasException(espera);
        }
        return chaves.stream().map(chave -> chave.contador().somar(chave.valor(), agora)).toList();
    }

    private synchronized void devolver(Contador.Janela reservada) {
        reservada.descontar();
    }

    /** Um limite para o endereço e outro, por padrão o triplo, para a rede IPv6 dele. Origem compartilhada não conta. */
    private static final class PorOrigem {

        private static final int VEZES_DA_REDE = 3;

        private final Contador endereco;
        private final Contador rede;

        PorOrigem(Limite limite) {
            this(limite, new Limite(limite.maximo() * VEZES_DA_REDE, limite.janela()));
        }

        PorOrigem(Limite porEndereco, Limite porRede) {
            this.endereco = new Contador(porEndereco);
            this.rede = new Contador(porRede);
        }

        List<Chave> chaves(Origem origem) {
            if (origem.compartilhada()) {
                return List.of();
            }
            Chave doEndereco = new Chave(endereco, origem.endereco());
            return origem.rede() == null
                    ? List.of(doEndereco) : List.of(doEndereco, new Chave(rede, origem.rede()));
        }

        void zerar() {
            endereco.zerar();
            rede.zerar();
        }
    }

    private record Chave(Contador contador, String valor) {
    }
}
