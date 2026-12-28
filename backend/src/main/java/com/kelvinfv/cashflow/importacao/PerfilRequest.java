package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import com.kelvinfv.cashflow.comum.Preenchido;
import com.kelvinfv.cashflow.comum.Textos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** "cabecalho" são as colunas devolvidas pela análise do arquivo. É nulo se o layout não tem cabeçalho. */
public record PerfilRequest(
        @Preenchido(message = "Informe o nome do perfil.")
        @Size(max = 60, message = "O nome do perfil pode ter no máximo 60 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "O nome do perfil contém caracteres inválidos.")
        String nome,

        @NotNull(message = "Informe o layout do arquivo.")
        @Valid
        Layout layout,

        @Size(min = 1, max = Layout.MAXIMO_COLUNAS, message = "O cabeçalho precisa ter de 1 a 50 colunas.")
        List<String> cabecalho) {

    private static final int MAXIMO_POR_COLUNA = 255;

    public PerfilRequest {
        nome = Textos.aparar(nome);
    }

    /** O que depende de mais de um campo, e os nomes das colunas, depois que as anotações limitaram a quantidade. */
    void conferirCoerencia() {
        layout.conferirCoerencia();
        if (layout.temCabecalho() && cabecalho == null) {
            throw invalido("Informe o cabeçalho do arquivo.");
        }
        if (!layout.temCabecalho() && cabecalho != null) {
            throw invalido("O layout diz que o arquivo não tem cabeçalho.");
        }
        if (cabecalho != null && !cabecalho.stream().allMatch(PerfilRequest::nomeValido)) {
            throw invalido("Os nomes das colunas podem ter até 255 caracteres, sem caracteres de controle.");
        }
    }

    private static boolean nomeValido(String coluna) {
        return coluna != null && coluna.length() <= MAXIMO_POR_COLUNA && coluna.matches(Textos.SEM_CONTROLE);
    }

    private static CampoInvalidoException invalido(String mensagem) {
        return new CampoInvalidoException("cabecalho", mensagem);
    }
}
