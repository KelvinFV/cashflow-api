package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import com.kelvinfv.cashflow.transacoes.Transacao;
import com.kelvinfv.cashflow.transacoes.TransacaoService;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Converte um registro do CSV em data, descrição e centavos, seguindo o layout. */
final class InterpretadorDeLinhas {

    static final String VALOR_AMBIGUO = "O valor está sem centavos e a coluna ao lado também é um número. Confira se "
            + "ele não foi partido por uma vírgula.";

    private static final int MAXIMO_DESCRICAO = 255;

    private static final Pattern QUEBRAS_E_TABULACOES = Pattern.compile("[\\t\\r\\n]+");
    private static final Pattern SEM_CONTROLE = Pattern.compile(Textos.SEM_CONTROLE);

    private final Layout layout;
    private final int minimoDeColunas;

    /** Nula quando a linha é lida sozinha. */
    private final EstruturaDoArquivo estrutura;

    /** O sinal da maioria dos débitos do arquivo: 1, -1 ou 0 se houver empate. Nulo quando não é para conferir. */
    private final Integer sinalDosDebitos;

    /** Olha cada linha sozinha, sem o que depende do resto do arquivo. */
    InterpretadorDeLinhas(Layout layout) {
        this(layout, null, null);
    }

    InterpretadorDeLinhas(Layout layout, Tabela tabela) {
        this(layout, new EstruturaDoArquivo(layout.separador(), tabela, layout.colunasUsadas()), tabela.dados());
    }

    private InterpretadorDeLinhas(Layout layout, EstruturaDoArquivo estrutura, List<RegistroCsv> dados) {
        this.layout = layout;
        this.minimoDeColunas = Collections.max(layout.colunasUsadas()) + 1;
        this.estrutura = estrutura;
        this.sinalDosDebitos = dados == null || layout.colunaDebito() == null ? null : sinalDaMaioria(dados);
    }

    LinhaLida interpretar(RegistroCsv registro) {
        if (!registro.valido()) {
            return new LinhaLida(registro.numero(), null, null, null, registro.erro());
        }
        if (registro.campos().size() < minimoDeColunas) {
            return new LinhaLida(registro.numero(), null, null, null, "A linha tem menos colunas que o esperado.");
        }
        if (estrutura != null) {
            try {
                estrutura.conferir(registro, layout.colunaValor());
            } catch (LinhaInvalidaException erro) {
                return new LinhaLida(registro.numero(), null, null, null, erro.getMessage());
            }
        }
        Motivo motivo = new Motivo();
        LocalDate data = motivo.tentar(() -> lerData(registro));
        String descricao = motivo.tentar(() -> lerDescricao(registro));
        Long valor = motivo.tentar(() -> layout.colunaValor() != null ? lerValorUnico(registro) : lerPar(registro));
        return new LinhaLida(registro.numero(), data, descricao, valor, motivo.primeiro,
                motivo.primeiro == null && valorAmbiguo(registro) ? VALOR_AMBIGUO : null);
    }

    private boolean valorAmbiguo(RegistroCsv registro) {
        return estrutura != null && Stream.of(layout.colunaValor(), layout.colunaDebito(), layout.colunaCredito())
                .anyMatch(coluna -> coluna != null && estrutura.valorAmbiguo(registro, coluna));
    }

    private int sinalDaMaioria(List<RegistroCsv> dados) {
        return Integer.signum(dados.stream()
                .map(registro -> Textos.aparar(registro.campo(layout.colunaDebito())))
                .mapToInt(debito -> Long.signum(LeitorDeValor.ler(debito, layout.decimal()).orElse(0)))
                .sum());
    }

    private LocalDate lerData(RegistroCsv registro) {
        LocalDate data = LeitorDeData.ler(Textos.aparar(registro.campo(layout.colunaData())))
                .orElseThrow(() -> new LinhaInvalidaException("A data é inválida. Use dd/mm/aaaa ou aaaa-mm-dd."));
        if (!TransacaoService.dataPermitida(data)) {
            throw new LinhaInvalidaException(TransacaoService.DATA_FORA_DA_FAIXA);
        }
        return data;
    }

    private String lerDescricao(RegistroCsv registro) {
        String bruta = registro.campo(layout.colunaDescricao());
        String descricao = Textos.aparar(QUEBRAS_E_TABULACOES.matcher(bruta).replaceAll(" "));
        if (descricao.length() > MAXIMO_DESCRICAO) {
            throw new LinhaInvalidaException("A descrição passa de " + MAXIMO_DESCRICAO + " caracteres.");
        }
        if (!SEM_CONTROLE.matcher(descricao).matches()) {
            throw new LinhaInvalidaException("A descrição contém caracteres inválidos.");
        }
        // Normaliza antes porque um texto só com acentos soltos também é vazio, como em @Preenchido.
        if (Textos.aparar(Textos.normalizar(descricao)).isEmpty()) {
            throw new LinhaInvalidaException("A descrição está vazia.");
        }
        return descricao;
    }

    private long lerValorUnico(RegistroCsv registro) {
        if (Textos.aparar(registro.campo(layout.colunaValor())).isEmpty()) {
            throw new LinhaInvalidaException("O valor está vazio.");
        }
        long valor = lerCentavos(registro, layout.colunaValor());
        if (valor == 0) {
            throw new LinhaInvalidaException("O valor não pode ser zero.");
        }
        return layout.inverterSinal() ? -valor : valor;
    }

    /**
     * O sinal vem da coluna: alguns bancos escrevem todos os débitos negativos, outros todos positivos. Um sinal
     * diferente dos outros pode ser um estorno. Como não dá para saber, a linha é recusada em vez de adivinhar.
     */
    private long lerPar(RegistroCsv registro) {
        long debito = lerOpcional(registro, layout.colunaDebito());
        long credito = lerOpcional(registro, layout.colunaCredito());
        if (debito != 0 && credito != 0) {
            throw new LinhaInvalidaException("Débito e crédito estão preenchidos. Só um deles pode ter valor.");
        }
        if (debito == 0 && credito == 0) {
            throw new LinhaInvalidaException("Débito e crédito estão vazios ou zerados.");
        }
        if (credito < 0) {
            throw new LinhaInvalidaException("O crédito está negativo. Se for um estorno, lance-o à mão.");
        }
        if (debito != 0 && sinalDosDebitos != null && Long.signum(debito) != sinalDosDebitos) {
            throw new LinhaInvalidaException("O arquivo mistura débitos positivos e negativos, e este pode ser um "
                    + "estorno. Confira e lance-o à mão.");
        }
        return debito != 0 ? -Math.abs(debito) : credito;
    }

    private long lerOpcional(RegistroCsv registro, int coluna) {
        return Textos.aparar(registro.campo(coluna)).isEmpty() ? 0 : lerCentavos(registro, coluna);
    }

    private long lerCentavos(RegistroCsv registro, int coluna) {
        if (estrutura != null && estrutura.valorPartido(registro, coluna)) {
            throw new LinhaInvalidaException(
                    "O valor parece partido por uma vírgula sem aspas. Confira o arquivo ou lance-o à mão.");
        }
        long valor = LeitorDeValor.ler(Textos.aparar(registro.campo(coluna)), layout.decimal())
                .orElseThrow(() -> new LinhaInvalidaException(
                        "O valor é inválido. Confira o separador decimal; são aceitas até duas casas."));
        if (Math.abs(valor) > Transacao.MAXIMO_CENTAVOS) {
            throw new LinhaInvalidaException("O valor não pode passar de R$ 10 bilhões.");
        }
        return valor;
    }

    /** Guarda o primeiro problema e deixa ler os outros campos, para a prévia mostrar o que foi entendido. */
    private static class Motivo {

        private String primeiro;

        <T> T tentar(Supplier<T> leitura) {
            try {
                return leitura.get();
            } catch (LinhaInvalidaException erro) {
                if (primeiro == null) {
                    primeiro = erro.getMessage();
                }
                return null;
            }
        }
    }
}
