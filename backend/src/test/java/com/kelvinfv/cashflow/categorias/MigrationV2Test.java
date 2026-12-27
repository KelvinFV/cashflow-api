package com.kelvinfv.cashflow.categorias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Migra um schema temporário do cashflow_test, sem mexer no schema que os outros testes usam. */
class MigrationV2Test extends TesteDeIntegracao {

    private static final String SCHEMA = "teste_migration_v2";

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String usuario;

    @Value("${spring.datasource.password}")
    private String senha;

    @Autowired
    private PlatformTransactionManager gerenciador;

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

    /** A V2 cria chaves estrangeiras para usuarios, então espera quem está gravando nessa tabela. */
    @Test
    void deveEsperarMaisQueOLimiteDasConexoesPorUmBloqueio() throws Exception {
        migrarAte("1");

        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> migracao = new TransactionTemplate(gerenciador).execute(transacao -> {
                jdbc.execute("lock table " + SCHEMA + ".usuarios in row exclusive mode");
                Future<?> pedido = executor.submit(() -> configurar("2").initSql("set lock_timeout = '100ms'")
                        .load().migrate());
                await().pollInSameThread().atMost(Duration.ofSeconds(10))
                        .until(() -> pedido.isDone() || !bloqueadosPorEstaTransacao().isEmpty());
                jdbc.execute("select pg_sleep(0.5)");
                assertThat(bloqueadosPorEstaTransacao()).as("a migration deveria continuar esperando").hasSize(1);
                return pedido;
            });
            migracao.get(20, TimeUnit.SECONDS);
        }

        assertThat(jdbc.queryForObject("select count(*) from " + SCHEMA + ".categorias", Long.class)).isZero();
    }

    private void migrarAte(String versao) {
        configurar(versao).load().migrate();
    }

    private FluentConfiguration configurar(String versao) {
        return Flyway.configure().dataSource(url, usuario, senha).schemas(SCHEMA).target(versao);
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
