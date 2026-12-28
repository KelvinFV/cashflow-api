package com.kelvinfv.cashflow.comum;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Impede a subida quando falta configuração sensível. É um BeanFactoryPostProcessor para
 * rodar antes de qualquer conexão com o banco e listar todos os problemas de uma vez.
 */
@Component
public class ConfiguracaoObrigatoria implements BeanFactoryPostProcessor, EnvironmentAware {

    static final int TAMANHO_MINIMO_SEGREDO = 32;

    /** Quem conhece o segredo entra como qualquer usuário. Cada um destes só serve no próprio perfil. */
    private static final Map<String, String> PERFIL_DO_SEGREDO_PUBLICO = Map.of(
            "segredo-apenas-para-desenvolvimento-local", "dev",
            "segredo-usado-somente-nos-testes-automatizados", "test");

    private Environment ambiente;

    @Override
    public void setEnvironment(Environment environment) {
        this.ambiente = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        List<String> problemas = new ArrayList<>();
        exigir("spring.datasource.url", "DB_URL", problemas);
        exigir("spring.datasource.username", "DB_USUARIO", problemas);
        exigir("spring.datasource.password", "DB_SENHA", problemas);
        if (exigir("cashflow.jwt.segredo", "JWT_SEGREDO", problemas)) {
            String segredo = ambiente.getProperty("cashflow.jwt.segredo", "");
            if (segredo.getBytes(StandardCharsets.UTF_8).length < TAMANHO_MINIMO_SEGREDO) {
                problemas.add("JWT_SEGREDO precisa ter pelo menos " + TAMANHO_MINIMO_SEGREDO + " bytes");
            }
            String perfil = PERFIL_DO_SEGREDO_PUBLICO.get(segredo);
            if (perfil != null && !ambiente.matchesProfiles(perfil)) {
                problemas.add("JWT_SEGREDO tem um valor público, que está no repositório. Gere outro");
            }
        }
        if (ambiente.matchesProfiles("dev & demo")) {
            problemas.add("os perfis dev e demo não podem ser usados juntos (veja application-dev.yml)");
        }
        if (!problemas.isEmpty()) {
            throw new IllegalStateException("Configuração inválida, a aplicação não vai subir: "
                    + String.join("; ", problemas)
                    + ". Para desenvolver localmente, use o perfil dev (mvnw spring-boot:run).");
        }
    }

    private boolean exigir(String propriedade, String variavel, List<String> problemas) {
        if (ambiente.getProperty(propriedade, "").isBlank()) {
            problemas.add("defina a variável de ambiente " + variavel);
            return false;
        }
        return true;
    }
}
