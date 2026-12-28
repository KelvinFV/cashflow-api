package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.CampoInvalidoException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Como ler o CSV de um banco. É o mesmo objeto no JSON e nas colunas da tabela de perfis. As colunas do arquivo
 * são numeradas a partir de 0. O valor vem em uma coluna só ou no par débito e crédito; inverterSinal só vale
 * para a coluna única.
 */
@Embeddable
public record Layout(
        @NotNull(message = "Informe o separador das colunas.")
        @Enumerated(EnumType.STRING)
        @Column(nullable = false, length = 20)
        Separador separador,

        @NotNull(message = "Informe o separador decimal.")
        @Enumerated(EnumType.STRING)
        @Column(name = "separador_decimal", nullable = false, length = 20)
        SeparadorDecimal decimal,

        @NotNull(message = "Informe se o arquivo tem cabeçalho.")
        @Column(name = "tem_cabecalho", nullable = false)
        Boolean temCabecalho,

        @NotNull(message = "Informe a coluna da data.")
        @Min(value = 0, message = FAIXA)
        @Max(value = MAXIMO_COLUNAS - 1, message = FAIXA)
        @Column(name = "coluna_data", nullable = false)
        Integer colunaData,

        @NotNull(message = "Informe a coluna da descrição.")
        @Min(value = 0, message = FAIXA)
        @Max(value = MAXIMO_COLUNAS - 1, message = FAIXA)
        @Column(name = "coluna_descricao", nullable = false)
        Integer colunaDescricao,

        @Min(value = 0, message = FAIXA)
        @Max(value = MAXIMO_COLUNAS - 1, message = FAIXA)
        @Column(name = "coluna_valor")
        Integer colunaValor,

        @Min(value = 0, message = FAIXA)
        @Max(value = MAXIMO_COLUNAS - 1, message = FAIXA)
        @Column(name = "coluna_debito")
        Integer colunaDebito,

        @Min(value = 0, message = FAIXA)
        @Max(value = MAXIMO_COLUNAS - 1, message = FAIXA)
        @Column(name = "coluna_credito")
        Integer colunaCredito,

        @NotNull(message = "Informe se o sinal deve ser invertido.")
        @Column(name = "inverter_sinal", nullable = false)
        Boolean inverterSinal) {

    static final int MAXIMO_COLUNAS = 50;

    private static final String FAIXA = "A coluna precisa ficar entre 0 e 49.";

    /** O que depende de mais de um campo. As anotações acima já conferiram cada um sozinho. */
    void conferirCoerencia() {
        if (colunaValor != null && (colunaDebito != null || colunaCredito != null)) {
            throw invalida("colunaValor", "Use a coluna do valor ou as de débito e crédito, não as duas formas.");
        }
        if (colunaValor == null && colunaDebito == null && colunaCredito == null) {
            throw invalida("colunaValor", "Informe a coluna do valor, ou as de débito e crédito.");
        }
        if (colunaValor == null && colunaDebito == null) {
            throw invalida("colunaDebito", "Informe também a coluna de débito.");
        }
        if (colunaValor == null && colunaCredito == null) {
            throw invalida("colunaCredito", "Informe também a coluna de crédito.");
        }
        Set<Integer> usadas = new HashSet<>();
        colunas().forEach((campo, coluna) -> {
            if (!usadas.add(coluna)) {
                throw invalida(campo, "Esta coluna já foi escolhida para outro campo.");
            }
        });
        if (inverterSinal && colunaValor == null) {
            throw invalida("inverterSinal", "Com débito e crédito, o sinal vem da coluna e não pode ser invertido.");
        }
    }

    void conferirColunasDoArquivo(int quantidade) {
        colunas().forEach((campo, coluna) -> {
            if (coluna >= quantidade) {
                throw invalida(campo, "O arquivo não tem esta coluna.");
            }
        });
    }

    Collection<Integer> colunasUsadas() {
        return colunas().values();
    }

    /** Só as colunas informadas, com o nome do campo de cada uma. */
    private Map<String, Integer> colunas() {
        Map<String, Integer> colunas = new LinkedHashMap<>();
        colunas.put("colunaData", colunaData);
        colunas.put("colunaDescricao", colunaDescricao);
        colunas.put("colunaValor", colunaValor);
        colunas.put("colunaDebito", colunaDebito);
        colunas.put("colunaCredito", colunaCredito);
        colunas.values().removeIf(coluna -> coluna == null);
        return colunas;
    }

    static CampoInvalidoException invalida(String campo, String mensagem) {
        return new CampoInvalidoException("layout." + campo, mensagem);
    }
}
