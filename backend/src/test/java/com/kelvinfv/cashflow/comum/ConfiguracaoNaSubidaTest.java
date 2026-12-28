package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;

import com.kelvinfv.cashflow.CashflowApplication;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.StandardEnvironment;

/** Sobe com o application.yml base, sem perfil e sem as variáveis de ambiente da máquina, e não toca no banco. */
class ConfiguracaoNaSubidaTest {

    private static final String[] VARIAVEIS = {
            "DB_URL=jdbc:postgresql://exemplo.test/banco",
            "DB_USUARIO=usuario",
            "DB_SENHA=senha-ficticia",
            "JWT_SEGREDO=segredo-ficticio-com-mais-de-32-bytes"};

    private final ApplicationContextRunner base = new ApplicationContextRunner()
            .withInitializer(contexto -> contexto.getEnvironment().getPropertySources()
                    .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME))
            .withInitializer(new ConfigDataApplicationContextInitializer());

    @Test
    void deveImpedirASubidaDaAplicacaoInteiraQuandoNadaFoiDefinido() {
        base.withUserConfiguration(CashflowApplication.class).run(contexto -> assertThat(contexto)
                .hasFailed().getFailure()
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("Configuração inválida, a aplicação não vai subir")
                .hasMessageContainingAll("DB_URL", "DB_USUARIO", "DB_SENHA", "JWT_SEGREDO"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DB_URL", "DB_USUARIO", "DB_SENHA", "JWT_SEGREDO"})
    void deveImpedirASubidaQuandoFaltaSoUma(String ausente) {
        String[] outras = Arrays.stream(VARIAVEIS).filter(par -> !par.startsWith(ausente + "=")).toArray(String[]::new);
        assertThat(outras).hasSize(3);

        base.withUserConfiguration(SoOPacoteComum.class).withPropertyValues(outras).run(contexto -> assertThat(contexto)
                .hasFailed().getFailure()
                .hasMessageContaining("não vai subir: defina a variável de ambiente " + ausente + ". "));
    }

    /** Controle: prova que as falhas acima vêm só das variáveis que faltam. */
    @Test
    void deveSubirQuandoTodasForamDefinidas() {
        base.withUserConfiguration(SoOPacoteComum.class).withPropertyValues(VARIAVEIS).run(contexto ->
                assertThat(contexto).hasNotFailed().hasSingleBean(ConfiguracaoObrigatoria.class));
    }

    /** Os testes de integração usam um limite maior (application-test.yml), então o de produção é conferido aqui. */
    @Test
    void deveLimitarAEsperaPorBloqueioEmTodasAsConexoes() {
        base.withUserConfiguration(SoOPacoteComum.class).withPropertyValues(VARIAVEIS).run(contexto ->
                assertThat(contexto.getEnvironment().getProperty("spring.datasource.hikari.connection-init-sql"))
                        .isEqualTo("set lock_timeout = '2s'"));
    }

    /** Uma conexão morta não pode prender a thread para sempre. A subida dos testes já migra o banco com o limite. */
    @Test
    void deveLimitarAEsperaPelaRespostaDoBanco() {
        base.withUserConfiguration(SoOPacoteComum.class).withPropertyValues(VARIAVEIS).run(contexto -> {
            String driver = "spring.datasource.hikari.data-source-properties.";
            assertThat(contexto.getEnvironment().getProperty(driver + "socketTimeout")).isEqualTo("60");
            assertThat(contexto.getEnvironment().getProperty(driver + "tcpKeepAlive")).isEqualTo("true");
        });
    }

    @Configuration
    @ComponentScan(basePackageClasses = ConfiguracaoObrigatoria.class)
    static class SoOPacoteComum {
    }
}
