package com.kelvinfv.cashflow.orcamentos;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.util.List;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

/** Migra um schema temporário do cashflow_test, já com dados da V3, sem mexer no schema dos outros testes. */
class MigrationV4Test extends TesteDeIntegracao {

    private static final String SCHEMA = "teste_migration_v4";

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
    void deveManterOsDadosDaV3EAceitarOrcamentosEMetasDeQuemJaExistia() {
        migrarAte("3");
        long ana = inserir("usuarios (nome, email, senha_hash, criado_em) "
                + "values ('Pessoa Fictícia', 'ana@exemplo.test', 'hash-ficticio', now())");
        long conta = inserir("contas (usuario_id, nome, tipo, criado_em) values (?, 'Banco', 'CORRENTE', now())", ana);
        long categoria = inserir("categorias (usuario_id, nome, criado_em) values (?, 'Mercado', now())", ana);
        inserir("regras (usuario_id, texto, texto_normalizado, categoria_id, prioridade, criado_em) "
                + "values (?, 'feira', 'FEIRA', ?, 1, now())", ana, categoria);
        inserir("transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, descricao_original, "
                + "descricao_original_normalizada, valor_centavos, categoria_id, categoria_manual, criado_em) "
                + "values (?, ?, date '2026-12-01', 'Feira', 'FEIRA', 'Feira', 'FEIRA', -1000, ?, true, now())",
                ana, conta, categoria);
        inserir("perfis_de_importacao (usuario_id, nome, separador, separador_decimal, tem_cabecalho, coluna_data, "
                + "coluna_descricao, coluna_valor, inverter_sinal, cabecalho, criado_em) values (?, 'Banco', "
                + "'PONTO_E_VIRGULA', 'VIRGULA', true, 0, 1, 2, false, array['data', 'descricao', 'valor'], now())",
                ana);
        List<String> antes = fotografia();
        assertThat(antes).hasSize(6);

        migrarAte("4");

        assertThat(fotografia()).isEqualTo(antes);
        assertThat(contar("orcamentos")).isZero();
        assertThat(contar("metas")).isZero();
        assertThat(jdbc.queryForList("select indexname from pg_indexes where schemaname = ? "
                + "and tablename in ('orcamentos', 'metas')", String.class, SCHEMA)).containsExactlyInAnyOrder(
                        "orcamentos_pkey", "uk_orcamentos_usuario_mes_categoria", "metas_pkey", "idx_metas_usuario");

        inserir("orcamentos (usuario_id, categoria_id, mes, limite_centavos, criado_em) "
                + "values (?, ?, date '2026-12-01', 1, now())", ana, categoria);
        inserir("metas (usuario_id, nome, valor_alvo_centavos, valor_guardado_centavos, prazo, criado_em) "
                + "values (?, 'Viagem', 1, 0, date '2027-06-30', now())", ana);
        jdbc.update("delete from " + SCHEMA + ".categorias where id = ?", categoria);
        assertThat(contar("orcamentos")).isZero();
        assertThat(contar("metas")).isEqualTo(1);
        assertThat(contar("transacoes")).isEqualTo(1);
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

    private List<String> fotografia() {
        return Stream.of("usuarios", "contas", "categorias", "regras", "transacoes", "perfis_de_importacao")
                .flatMap(tabela -> jdbc.queryForList("select to_jsonb(t)::text from " + SCHEMA + "." + tabela
                        + " t order by id", String.class).stream())
                .toList();
    }
}
