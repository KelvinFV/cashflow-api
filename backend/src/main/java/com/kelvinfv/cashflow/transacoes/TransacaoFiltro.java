package com.kelvinfv.cashflow.transacoes;

import com.kelvinfv.cashflow.comum.Textos;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Parâmetros da listagem. Todos são opcionais. */
public record TransacaoFiltro(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate de,

        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate ate,

        Long contaId,

        Long categoriaId,

        Boolean semCategoria,

        @Size(max = 255, message = "O texto pode ter no máximo 255 caracteres.")
        @Pattern(regexp = Textos.SEM_CONTROLE, message = "O texto contém caracteres inválidos.")
        String texto,

        @Schema(defaultValue = "0")
        @Min(value = 0, message = "A página começa em 0.")
        @Max(value = 1_000_000, message = "A página pode ser no máximo 1000000.")
        Integer pagina,

        @Schema(defaultValue = "20")
        @Min(value = 1, message = "O tamanho precisa ficar entre 1 e 100.")
        @Max(value = 100, message = "O tamanho precisa ficar entre 1 e 100.")
        Integer tamanho) {

    public TransacaoFiltro {
        texto = Textos.aparar(texto);
        semCategoria = semCategoria != null && semCategoria;
        pagina = pagina == null ? 0 : pagina;
        tamanho = tamanho == null ? 20 : tamanho;
    }
}
