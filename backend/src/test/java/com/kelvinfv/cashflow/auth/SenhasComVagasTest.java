package com.kelvinfv.cashflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.security.crypto.password.PasswordEncoder;

@Timeout(20)
class SenhasComVagasTest {

    private final CountDownLatch comecaram = new CountDownLatch(2);
    private final CountDownLatch soltar = new CountDownLatch(1);

    /** Fica calculando até o teste soltar, ou por 3 s, para uma falha não travar a suíte. */
    private final PasswordEncoder lento = new PasswordEncoder() {
        @Override
        public String encode(CharSequence senha) {
            comecaram.countDown();
            try {
                soltar.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException erro) {
                throw new IllegalStateException(erro);
            }
            return "hash";
        }

        @Override
        public boolean matches(CharSequence senha, String hash) {
            if (senha.equals("quebra")) {
                throw new IllegalArgumentException("simulado");
            }
            return encode(senha).equals(hash);
        }
    };

    @Test
    void deveCalcularDoisDeCadaVezERecusarQuemEsperaDemais() throws Exception {
        PasswordEncoder senhas = new SenhasComVagas(lento, 2, Duration.ofMillis(50));
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<String> cadastro = executor.submit(() -> senhas.encode("a"));
            Future<Boolean> login = executor.submit(() -> senhas.matches("a", "hash"));
            comecaram.await();

            assertThatThrownBy(() -> senhas.matches("a", "hash")).isInstanceOf(ServicoOcupadoException.class)
                    .hasMessageContaining("Muita gente entrando ao mesmo tempo");
            assertThatThrownBy(() -> senhas.encode("a")).isInstanceOf(ServicoOcupadoException.class);

            soltar.countDown();
            assertThat(cadastro.get()).isEqualTo("hash");
            assertThat(login.get()).isTrue();
        }
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> senhas.matches("quebra", "hash")).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(senhas.encode("a")).as("as vagas voltaram, inclusive as de quem falhou").isEqualTo("hash");
    }
}
