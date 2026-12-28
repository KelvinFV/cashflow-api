package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * O BCrypt gasta muita CPU de propósito. Aqui só alguns cálculos rodam ao mesmo tempo, para uma enxurrada de logins
 * não parar o resto da API. A espera é igual com ou sem cadastro, porque o login calcula sempre.
 */
class SenhasComVagas implements PasswordEncoder {

    private final PasswordEncoder encoder;
    private final Semaphore vagas;
    private final Duration espera;

    SenhasComVagas(PasswordEncoder encoder, int vagas, Duration espera) {
        this.encoder = encoder;
        this.vagas = new Semaphore(vagas, true);
        this.espera = espera;
    }

    @Override
    public String encode(CharSequence senha) {
        return comVaga(() -> encoder.encode(senha));
    }

    @Override
    public boolean matches(CharSequence senha, String hash) {
        return comVaga(() -> encoder.matches(senha, hash));
    }

    private <T> T comVaga(Supplier<T> calculo) {
        if (!conseguiuVaga()) {
            throw new ServicoOcupadoException("Muita gente entrando ao mesmo tempo. Tente de novo em instantes.");
        }
        try {
            return calculo.get();
        } finally {
            vagas.release();
        }
    }

    private boolean conseguiuVaga() {
        try {
            return vagas.tryAcquire(espera.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException erro) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
