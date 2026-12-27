package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Informe o e-mail.")
        @Size(max = 254, message = "O e-mail pode ter no máximo 254 caracteres.")
        @Email(regexp = Textos.SEM_CONTROLE, message = "Informe um e-mail válido.")
        String email,

        @NotEmpty(message = "Informe a senha.")
        String senha) {

    public LoginRequest {
        email = AuthService.normalizarEmail(email);
    }

    @Override
    public String toString() {
        return "LoginRequest[senha omitida]";
    }
}
