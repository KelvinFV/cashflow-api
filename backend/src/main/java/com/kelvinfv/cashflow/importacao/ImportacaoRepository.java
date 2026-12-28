package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.Textos;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** SQL em lote, que o JPA faria linha por linha. Usa a mesma transação dos repositórios JPA. */
@Repository
public class ImportacaoRepository {

    private static final int TAMANHO_DO_LOTE = 1_000;

    private final NamedParameterJdbcTemplate jdbc;

    public ImportacaoRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Quantas transações da conta existem para cada impressão digital. É uma consulta só para o arquivo inteiro: as
     * três listas viram uma tabela (unnest), e o LATERAL faz uma busca no índice para cada linha dela.
     *
     * <p>O LATERAL é mais longo que um JOIN, mas o tempo dele não depende do plano escolhido. Medido com 5.000 linhas
     * em sete cenários, ficou sempre perto de 0,1 s ou menos. O JOIN foi igual em quase todos, mas levou de 4 a 84 s
     * com o plano genérico de um comando preparado e estatísticas de quando a tabela estava vazia: o PostgreSQL
     * comparou todas as linhas entre si. O usuário é conferido pela conta para o índice bastar, sem ler a tabela.
     */
    Map<ImpressaoDigital, Long> contarGravadas(Long contaId, Long usuarioId, Collection<ImpressaoDigital> procuradas) {
        List<ImpressaoDigital> distintas = procuradas.stream().distinct().toList();
        Map<ImpressaoDigital, Long> quantidades = new HashMap<>();
        if (distintas.isEmpty()) {
            return quantidades;
        }
        MapSqlParameterSource parametros = new MapSqlParameterSource()
                .addValue("contaId", contaId)
                .addValue("usuarioId", usuarioId)
                .addValue("datas", distintas.stream().map(i -> i.data().toString()).toArray(String[]::new))
                .addValue("valores", distintas.stream().map(ImpressaoDigital::valorCentavos).toArray(Long[]::new))
                .addValue("descricoes",
                        distintas.stream().map(ImpressaoDigital::descricaoNormalizada).toArray(String[]::new));
        jdbc.query("""
                select arquivo.data, arquivo.valor_centavos, arquivo.descricao, gravadas.quantidade
                from unnest(cast(:datas as date[]), cast(:valores as bigint[]), cast(:descricoes as text[]))
                    as arquivo (data, valor_centavos, descricao)
                cross join lateral (
                    select count(*) as quantidade from transacoes t
                    where t.conta_id = (select id from contas where id = :contaId and usuario_id = :usuarioId)
                        and t.data = arquivo.data
                        and t.valor_centavos = arquivo.valor_centavos
                        and t.descricao_original_normalizada = arquivo.descricao
                ) gravadas
                where gravadas.quantidade > 0
                """, parametros, linha -> {
                    quantidades.put(new ImpressaoDigital(linha.getObject("data", LocalDate.class),
                            linha.getLong("valor_centavos"), linha.getString("descricao")),
                            linha.getLong("quantidade"));
                });
        return quantidades;
    }

    void gravar(List<LinhaConferida> linhas, Long contaId, Long usuarioId, Instant criadoEm) {
        jdbc.getJdbcTemplate().batchUpdate("""
                insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada,
                    descricao_original, descricao_original_normalizada, valor_centavos, categoria_id,
                    categoria_manual, criado_em)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, false, ?)
                """, linhas, TAMANHO_DO_LOTE, (comando, conferida) -> {
                    LinhaLida linha = conferida.linha();
                    String normalizada = Textos.normalizar(linha.descricao());
                    comando.setLong(1, usuarioId);
                    comando.setLong(2, contaId);
                    comando.setObject(3, linha.data());
                    comando.setString(4, linha.descricao());
                    comando.setString(5, normalizada);
                    comando.setString(6, linha.descricao());
                    comando.setString(7, normalizada);
                    comando.setLong(8, linha.valorCentavos());
                    comando.setObject(9, conferida.categoria() == null ? null : conferida.categoria().getId(),
                            Types.BIGINT);
                    comando.setTimestamp(10, Timestamp.from(criadoEm));
                });
    }
}
