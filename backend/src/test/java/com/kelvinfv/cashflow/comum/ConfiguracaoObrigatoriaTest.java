package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;

class ConfiguracaoObrigatoriaTest {

    private final MockEnvironment ambiente = new MockEnvironment()
            .withProperty("spring.datasource.url", "jdbc:postgresql://exemplo.test/banco")
            .withProperty("spring.datasource.username", "usuario")
            .withProperty("spring.datasource.password", "senha-ficticia")
            .withProperty("cashflow.jwt.segredo", "s".repeat(32));

    @Test
    void deveAceitarConfiguracaoCompletaComSegredoDe32Bytes() {
        assertThatCode(this::validar).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({
            "spring.datasource.url,      DB_URL",
            "spring.datasource.username, DB_USUARIO",
            "spring.datasource.password, DB_SENHA",
            "cashflow.jwt.segredo,       JWT_SEGREDO"})
    void deveImpedirSubidaQuandoFaltaUmaVariavel(String propriedade, String variavel) {
        for (String vazio : new String[] {"", "   "}) {
            ambiente.setProperty(propriedade, vazio);

            assertThatThrownBy(this::validar)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("não vai subir: defina a variável de ambiente " + variavel + ". ")
                    .hasMessageNotContaining("bytes");
        }
    }

    @Test
    void deveListarTodasAsVariaveisDeUmaVezQuandoNadaFoiDefinido() {
        ConfiguracaoObrigatoria configuracao = new ConfiguracaoObrigatoria();
        configuracao.setEnvironment(new MockEnvironment());

        assertThatThrownBy(() -> configuracao.postProcessBeanFactory(new DefaultListableBeanFactory()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContainingAll("DB_URL", "DB_USUARIO", "DB_SENHA", "JWT_SEGREDO");
    }

    @Test
    void deveRecusarSegredoDe31BytesSemExporOValor() {
        String segredo = "s".repeat(31);
        ambiente.setProperty("cashflow.jwt.segredo", segredo);

        assertThatThrownBy(this::validar)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SEGREDO precisa ter pelo menos 32 bytes")
                .hasMessageNotContaining(segredo);
    }

    @Test
    void deveMedirOSegredoEmBytesENaoEmCaracteres() {
        ambiente.setProperty("cashflow.jwt.segredo", "é".repeat(16));

        assertThatCode(this::validar).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({
            "segredo-apenas-para-desenvolvimento-local,      dev,  test",
            "segredo-usado-somente-nos-testes-automatizados, test, dev"})
    void deveRecusarSegredoPublicoForaDoPerfilDele(String segredo, String dono, String outro) {
        ambiente.setProperty("cashflow.jwt.segredo", segredo);
        for (String[] perfis : new String[][] {{}, {"demo"}, {outro}}) {
            ambiente.setActiveProfiles(perfis);
            assertThatThrownBy(this::validar).hasMessageContaining("JWT_SEGREDO tem um valor público")
                    .hasMessageNotContaining(segredo);
        }

        ambiente.setActiveProfiles(dono);
        assertThatCode(this::validar).doesNotThrowAnyException();
    }

    @Test
    void deveRecusarOsPerfisDevEDemoJuntos() {
        ambiente.setActiveProfiles("dev", "demo");
        assertThatThrownBy(this::validar).hasMessageContaining("os perfis dev e demo não podem ser usados juntos");

        ambiente.setActiveProfiles("demo");
        assertThatCode(this::validar).doesNotThrowAnyException();
    }

    /** Quem copiar os exemplos sem trocar o segredo não pode conseguir subir. */
    @Test
    void deveRecusarOValorDoArquivoDeExemplo() throws Exception {
        String segredo = Files.readAllLines(Path.of(".env.example")).stream()
                .filter(linha -> linha.startsWith("JWT_SEGREDO=")).findFirst().orElseThrow().substring(12);
        ambiente.setProperty("cashflow.jwt.segredo", segredo);

        assertThatThrownBy(this::validar).hasMessageContaining("JWT_SEGREDO precisa ter pelo menos 32 bytes");
    }

    private void validar() {
        ConfiguracaoObrigatoria configuracao = new ConfiguracaoObrigatoria();
        configuracao.setEnvironment(ambiente);
        configuracao.postProcessBeanFactory(new DefaultListableBeanFactory());
    }
}
