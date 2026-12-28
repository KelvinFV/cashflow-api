package com.kelvinfv.cashflow.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;

/** Migra um schema temporário do cashflow_test, já com dados da V4, sem mexer no schema dos outros testes. */
class MigrationV5Test extends TesteDeIntegracao {

    private static final String SCHEMA = "teste_migration_v5";

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String usuario;

    @Value("${spring.datasource.password}")
    private String senha;

    @BeforeEach
    @AfterEach
    void apagarSchema() {
        jdbc.execute("drop schema if exists " + SCHEMA + " cascade");
    }

    @Test
    void deveManterQuemJaExistiaComoNaoVisitante() {
        migrarAte("4");
        long ana = inserir("usuarios (nome, email, senha_hash, criado_em) "
                + "values ('Pessoa Fictícia', 'ana@exemplo.test', 'hash-ficticio', now())");
        Map<String, Object> antes = jdbc.queryForMap("select * from " + SCHEMA + ".usuarios where id = ?", ana);

        migrarAte("5");

        Map<String, Object> depois = jdbc.queryForMap("select * from " + SCHEMA + ".usuarios where id = ?", ana);
        assertThat(depois.remove("visitante")).isEqualTo(false);
        assertThat(depois).isEqualTo(antes);
        assertThat(contar("usuarios")).isEqualTo(1);
    }

    /** Uma marca posta por engano em um cadastro de verdade faria a limpeza apagar essa pessoa. */
    @Test
    void naoDeveAceitarVisitanteComSenhaOuEmailDeVerdade() {
        migrarAte("5");
        String colunas = "usuarios (nome, email, senha_hash, criado_em, visitante) values ('Visitante', ?, ?, now(), true)";

        assertThatThrownBy(() -> inserir(colunas, "a@demo.invalid", "hash-ficticio"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> inserir(colunas, "a@exemplo.test", "!"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(inserir(colunas, "a@demo.invalid", "!")).isPositive();
    }

    private void migrarAte(String versao) {
        Flyway.configure().dataSource(url, usuario, senha).schemas(SCHEMA).target(versao).load().migrate();
    }

    private long contar(String tabela) {
        return jdbc.queryForObject("select count(*) from " + SCHEMA + "." + tabela, Long.class);
    }

    private long inserir(String destinoEValores, Object... valores) {
        return jdbc.queryForObject("insert into " + SCHEMA + "." + destinoEValores + " returning id", Long.class,
                valores);
    }
}
