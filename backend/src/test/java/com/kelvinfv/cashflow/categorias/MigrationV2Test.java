package com.kelvinfv.cashflow.categorias;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

/** Migra um schema temporário do cashflow_test, sem mexer no schema que os outros testes usam. */
class MigrationV2Test extends TesteDeIntegracao {

    private static final String SCHEMA = "teste_migration_v2";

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
    void deveDarAsCategoriasPadraoAQuemSeCadastrouAntesDaV2() {
        migrarAte("1");
        long ana = inserirUsuario("ana@exemplo.test");
        long bia = inserirUsuario("bia@exemplo.test");

        migrarAte("2");

        assertThat(categoriasDe(ana)).hasSize(11).containsExactlyInAnyOrderElementsOf(CategoriaService.PADRAO);
        assertThat(categoriasDe(bia)).containsExactlyInAnyOrderElementsOf(CategoriaService.PADRAO);
        assertThat(jdbc.queryForObject("select count(*) from public.categorias", Long.class)).isZero();
    }

    private void migrarAte(String versao) {
        Flyway.configure().dataSource(url, usuario, senha).schemas(SCHEMA).target(versao).load().migrate();
    }

    private long inserirUsuario(String email) {
        return jdbc.queryForObject("insert into " + SCHEMA + ".usuarios (nome, email, senha_hash, criado_em) "
                + "values ('Pessoa Fictícia', ?, 'hash-ficticio', now()) returning id", Long.class, email);
    }

    private List<String> categoriasDe(long usuarioId) {
        return jdbc.queryForList("select nome from " + SCHEMA + ".categorias where usuario_id = ?",
                String.class, usuarioId);
    }
}
