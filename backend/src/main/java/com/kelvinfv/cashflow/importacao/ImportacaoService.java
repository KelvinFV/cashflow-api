package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.categorias.RegraService;
import com.kelvinfv.cashflow.contas.ContaService;
import com.kelvinfv.cashflow.limites.Origem;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;

/**
 * Análise, prévia e confirmação. Os métodos não abrem transação: o arquivo é lido antes, para não segurar uma
 * conexão do banco enquanto isso. A gravação tem a sua, em GravacaoDaImportacao. O arquivo chega como Supplier para
 * os bytes só serem copiados por quem conseguiu vaga.
 */
@Service
public class ImportacaoService {

    private final ContaService contas;
    private final RegraService regras;
    private final PerfilService perfis;
    private final Conferencia conferencia;
    private final GravacaoDaImportacao gravacao;
    private final VagasDeImportacao vagas;

    public ImportacaoService(ContaService contas, RegraService regras, PerfilService perfis, Conferencia conferencia,
            GravacaoDaImportacao gravacao, VagasDeImportacao vagas) {
        this.contas = contas;
        this.regras = regras;
        this.perfis = perfis;
        this.conferencia = conferencia;
        this.gravacao = gravacao;
        this.vagas = vagas;
    }

    public AnaliseResponse analisar(Supplier<byte[]> arquivo, AnaliseRequest fixado, Long usuarioId,
            Origem origem) {
        return vagas.conferir(usuarioId, origem, () -> {
            AnalisadorDeArquivo.Analise analise =
                    AnalisadorDeArquivo.analisar(TextoDoArquivo.decodificar(arquivo.get()), fixado);
            Long perfilId = EscolhaDePerfil.escolher(analise, perfis.salvos(usuarioId)).map(Perfil::getId).orElse(null);
            return new AnaliseResponse(analise.colunas(), analise.amostra(), analise.sugestao(), perfilId,
                    analise.avisos());
        });
    }

    public PreviaResponse previa(Supplier<byte[]> arquivo, PreviaRequest pedido, Long usuarioId, Origem origem) {
        return vagas.conferir(usuarioId, origem, () -> {
            contas.buscar(pedido.contaId(), usuarioId);
            List<LinhaLida> linhas = LeitorDeExtrato.ler(arquivo.get(), pedido.layout());
            return PreviaResponse.de(
                    conferencia.conferir(linhas, pedido.contaId(), usuarioId, regras.aplicador(usuarioId)));
        });
    }

    /** Refaz a leitura e a conferência: o que a prévia mostrou pode ter mudado, e o cliente não é confiável. */
    public ImportacaoResponse importar(Supplier<byte[]> arquivo, ImportacaoRequest pedido, Long usuarioId,
            Origem origem) {
        return vagas.importar(usuarioId, origem, () -> {
            contas.buscar(pedido.contaId(), usuarioId);
            List<LinhaLida> linhas = LeitorDeExtrato.ler(arquivo.get(), pedido.layout());
            return gravacao.gravar(linhas, pedido.contaId(), Set.copyOf(pedido.ignorar()), usuarioId);
        });
    }
}
