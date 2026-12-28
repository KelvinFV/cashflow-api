package com.kelvinfv.cashflow.comum;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Diz ao servidor de hospedagem que a API está no ar. Não consulta o banco de propósito: ele dorme sem uso, e uma
 * verificação a cada poucos segundos o manteria sempre acordado.
 */
@RestController
public class SaudeController {

    @GetMapping("/api/saude")
    @SecurityRequirements
    public Map<String, String> saude() {
        return Map.of("status", "ok");
    }
}
