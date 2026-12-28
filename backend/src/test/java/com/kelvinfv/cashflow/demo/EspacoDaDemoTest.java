package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.limites.EspacoDoBanco;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.unit.DataSize;

/** Um byte de limite faz o banco de teste contar como cheio. */
class EspacoDaDemoTest extends TesteDaDemo {

    @Autowired
    private EspacoDoBanco espaco;

    @AfterEach
    void voltarAosLimites() {
        limitar(DataSize.ofMegabytes(300), DataSize.ofMegabytes(900));
    }

    @Test
    void deveReceberVisitantesMesmoComAParteDosCadastrosCheia() throws Exception {
        limitar(DataSize.ofBytes(1), DataSize.ofMegabytes(900));
        assertThat(entrar().getStatus()).isEqualTo(201);

        limitar(DataSize.ofMegabytes(300), DataSize.ofBytes(1));
        MockHttpServletResponse recusada = entrar();
        assertThat(recusada.getStatus()).isEqualTo(503);
        assertThat(corpo(recusada)).contains("A demonstração está sem espaço para novos dados.");
        assertThat(visitantes()).isEqualTo(1);
    }

    /** Sem a V6, o espaço de quem sai demora a ser reaproveitado, e a conta de VisitanteService não fecha. */
    @Test
    void deveReaproveitarLogoOEspacoDeQuemSai() {
        assertThat(jdbc.queryForObject(
                "select array_to_string(reloptions, ' ') from pg_class where oid = 'transacoes'::regclass", String.class))
                .contains("autovacuum_vacuum_scale_factor=0", "autovacuum_vacuum_threshold=1000",
                        "autovacuum_vacuum_cost_delay=0");
    }

    private void limitar(DataSize cadastro, DataSize visitante) {
        ReflectionTestUtils.setField(espaco, "limiteCadastro", cadastro);
        ReflectionTestUtils.setField(espaco, "limiteVisitante", visitante);
    }
}
