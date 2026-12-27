package com.kelvinfv.cashflow.auth;

import com.kelvinfv.cashflow.comum.MaximoBytes;
import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CadastroRequest(
        @NotBlank(message = "Informe o nome.")
        @Size(max = 100, message = "O nome pode ter no máximo 100 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "O nome contém caracteres inválidos.")
        String nome,

        @NotBlank(message = "Informe o e-mail.")
        @Size(max = 254, message = "O e-mail pode ter no máximo 254 caracteres.")
        @Email(regexp = Textos.SEM_CONTROLE, message = "Informe um e-mail válido.")
        String email,

        @NotBlank(message = "Informe a senha.")
        @Size(min = 8, message = "A senha precisa ter no mínimo 8 caracteres.")
        @MaximoBytes(value = AuthService.MAXIMO_BYTES_SENHA,
                message = "A senha pode ter no máximo 72 bytes (letras acentuadas e emojis ocupam mais de um).")
        String senha) {

    public CadastroRequest {
        nome = Textos.aparar(nome);
        email = AuthService.normalizarEmail(email);
    }

    @Override
    public String toString() {
        return "CadastroRequest[senha omitida]";
    }
}
