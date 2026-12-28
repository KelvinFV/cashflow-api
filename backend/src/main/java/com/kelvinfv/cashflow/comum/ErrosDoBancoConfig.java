package com.kelvinfv.cashflow.comum;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.support.SQLErrorCodeSQLExceptionTranslator;
import org.springframework.jdbc.support.SQLExceptionTranslator;

/**
 * Faz o JdbcTemplate reconhecer os códigos do PostgreSQL. O tradutor padrão não conhece o do lock_timeout (55P03), e
 * a espera esgotada em um INSERT da importação daria 500 em vez de 409.
 */
@Configuration
public class ErrosDoBancoConfig {

    @Bean
    public SQLExceptionTranslator tradutorDeErrosDoBanco() {
        return new SQLErrorCodeSQLExceptionTranslator("PostgreSQL");
    }
}
