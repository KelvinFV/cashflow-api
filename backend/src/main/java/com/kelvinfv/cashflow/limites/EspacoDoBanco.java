package com.kelvinfv.cashflow.limites;

import com.kelvinfv.cashflow.comum.ServicoOcupadoException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

/**
 * Recusa o que faria o banco crescer quando ele chega perto do tamanho contratado. É a última barreira: os tetos por
 * usuário não bastam contra quem cria muitos usuários. Quem escolhe as rotas é GuardaDeEspaco.
 *
 * <p>São dois limites porque qualquer um pode criar cadastros até encher a parte deles, e eles não vencem. Os
 * visitantes vencem e têm um pior caso conhecido (veja VisitanteService), que cabe entre um limite e o outro.
 *
 * <p>Excluir não diminui o arquivo do PostgreSQL, só abre espaço dentro dele. Depois de uma limpeza grande, as
 * gravações só voltam com um VACUUM FULL feito à mão, ou aumentando BANCO_LIMITE_CADASTRO ou BANCO_LIMITE_VISITANTE.
 */
@Component
public class EspacoDoBanco {

    static final Duration VALIDADE_DA_MEDIDA = Duration.ofSeconds(30);

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final DataSize limiteCadastro;
    private final DataSize limiteVisitante;

    private volatile Medida ultima;

    public EspacoDoBanco(JdbcTemplate jdbc, Clock clock,
            @Value("${cashflow.banco.limite-cadastro}") DataSize limiteCadastro,
            @Value("${cashflow.banco.limite-visitante}") DataSize limiteVisitante) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.limiteCadastro = limiteCadastro;
        this.limiteVisitante = limiteVisitante;
    }

    /** Aceita uma medida de até 30 segundos: uma gravação comum quase não muda o tamanho. */
    public void conferir(boolean visitante) {
        Medida medida = ultima;
        Instant agora = clock.instant();
        // Fora do intervalo também se o relógio do servidor voltar.
        if (medida == null || Duration.between(medida.quando(), agora).abs().compareTo(VALIDADE_DA_MEDIDA) >= 0) {
            medida = medir(agora);
        }
        recusarSeCheio(medida, visitante);
    }

    /** Mede na hora, para o que grava muito de uma vez. */
    public void conferirAgora(boolean visitante) {
        recusarSeCheio(medir(clock.instant()), visitante);
    }

    private Medida medir(Instant agora) {
        long bytes = jdbc.queryForObject("select pg_database_size(current_database())", Long.class);
        Medida medida = new Medida(agora, bytes);
        ultima = medida;
        return medida;
    }

    private void recusarSeCheio(Medida medida, boolean visitante) {
        if (medida.bytes() < (visitante ? limiteVisitante : limiteCadastro).toBytes()) {
            return;
        }
        throw new ServicoOcupadoException(visitante
                ? "A demonstração está sem espaço para novos dados. Tente de novo mais tarde."
                : "Acabou o espaço reservado para quem tem cadastro. Quem já tem ainda pode consultar e excluir. "
                        + "Tente gravar de novo mais tarde.");
    }

    private record Medida(Instant quando, long bytes) {
    }
}
