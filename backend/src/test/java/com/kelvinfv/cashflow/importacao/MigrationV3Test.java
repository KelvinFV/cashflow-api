package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import com.kelvinfv.cashflow.comum.Textos;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

/** Migra um schema temporário do cashflow_test, já com dados da V2, sem mexer no schema dos outros testes. */
class MigrationV3Test extends TesteDeIntegracao {

    private static final String SCHEMA = "teste_migration_v3";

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
    void deveManterOsDadosDaV2ETrocarOIndiceDaConta() {
        migrarAte("2");
        long ana = inserir("usuarios (nome, email, senha_hash, criado_em) "
                + "values ('Pessoa Fictícia', 'ana@exemplo.test', 'hash-ficticio', now())");
        long conta = inserir("contas (usuario_id, nome, tipo, criado_em) values (?, 'Banco', 'CORRENTE', now())", ana);
        long categoria = inserir("categorias (usuario_id, nome, criado_em) values (?, 'Mercado', now())", ana);
        inserir("regras (usuario_id, texto, texto_normalizado, categoria_id, prioridade, criado_em) "
                + "values (?, 'feira', 'FEIRA', ?, 1, now())", ana, categoria);
        // Duas iguais no mesmo dia, que um índice único recusaria, e a maior descrição que o índice pode receber.
        String maior = IntStream.range(0, 255).mapToObj(i -> String.valueOf((char) (0xAC01 + i * 41 % 11_000)))
                .collect(Collectors.joining());
        for (String descricao : List.of("Feira", "Feira", maior)) {
            String normalizada = Textos.normalizar(descricao);
            inserir("transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, descricao_original, "
                    + "descricao_original_normalizada, valor_centavos, categoria_id, categoria_manual, criado_em) "
                    + "values (?, ?, date '2026-12-01', ?, ?, ?, ?, -1000, ?, true, now())",
                    ana, conta, descricao, normalizada, descricao, normalizada, categoria);
        }
        List<String> antes = fotografia();
        assertThat(antes).hasSize(7);

        migrarAte("3");

        assertThat(fotografia()).isEqualTo(antes);
        assertThat(jdbc.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename = 'transacoes'", String.class, SCHEMA))
                .contains("idx_transacoes_impressao_digital").doesNotContain("idx_transacoes_conta");
        assertThat(jdbc.queryForObject("select count(*) from " + SCHEMA + ".perfis_de_importacao", Long.class))
                .isZero();
        assertThat(jdbc.queryForObject("select data_type from information_schema.columns where table_schema = ? "
                + "and table_name = 'perfis_de_importacao' and column_name = 'cabecalho'", String.class, SCHEMA))
                .isEqualTo("ARRAY");
    }

    private void migrarAte(String versao) {
        Flyway.configure().dataSource(url, usuario, senha).schemas(SCHEMA).target(versao).load().migrate();
    }

    private long inserir(String destinoEValores, Object... valores) {
        return jdbc.queryForObject("insert into " + SCHEMA + "." + destinoEValores + " returning id", Long.class,
                valores);
    }

    private List<String> fotografia() {
        return Stream.of("usuarios", "contas", "categorias", "regras", "transacoes")
                .flatMap(tabela -> jdbc.queryForList("select to_jsonb(t)::text from " + SCHEMA + "." + tabela
                        + " t order by id", String.class).stream())
                .toList();
    }
}
