package com.kelvinfv.cashflow.demo;

import com.kelvinfv.cashflow.categorias.CategoriaService;
import com.kelvinfv.cashflow.comum.Textos;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * SQL em lote, na mesma transação dos repositórios JPA. Cada tabela é gravada com um comando só, em que as listas
 * viram uma tabela (unnest): com o banco em outra máquina, o que demora são as idas até ele, e não as linhas.
 */
@Repository
class VisitanteRepository {

    /** Bloqueios deste tipo têm dois números. Os da reaplicação de regras têm um só, então nunca se misturam. */
    private static final int BLOQUEIO_DO_TETO = 1;

    private final NamedParameterJdbcTemplate jdbc;

    VisitanteRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Só os que ainda não venceram: outra limpeza pode estar apagando os outros agora. */
    long contarVigentes(Instant criadosDesde) {
        return jdbc.queryForObject("select count(*) from usuarios where visitante and criado_em >= :desde",
                new MapSqlParameterSource("desde", Timestamp.from(criadosDesde)), Long.class);
    }

    /** Vale até o fim da transação. */
    void bloquearTeto() {
        jdbc.getJdbcTemplate().query("select pg_advisory_xact_lock(0, " + BLOQUEIO_DO_TETO + ")", linha -> { });
    }

    void gravar(DadosDeExemplo dados, Long usuarioId, Instant criadoEm) {
        gravarContas(dados.contas(), usuarioId, criadoEm);
        gravarCategorias(usuarioId, criadoEm);
        gravarRegras(dados.regras(), usuarioId, criadoEm);
        gravarOrcamentos(dados.orcamentos(), usuarioId, criadoEm);
        gravarMetas(dados.metas(), usuarioId, criadoEm);
        gravarTransacoes(dados.transacoes(), usuarioId, criadoEm);
    }

    /**
     * Escolhe e bloqueia até tantos visitantes vencidos. Quem já está bloqueado, por outra limpeza ou por um pedido em
     * andamento, fica para a próxima vez.
     */
    List<Long> bloquearVencidos(Instant criadosAntesDe, int maximo) {
        return jdbc.queryForList("""
                select id from usuarios where visitante and criado_em < :limite
                order by id limit :maximo for update skip locked
                """, new MapSqlParameterSource("limite", Timestamp.from(criadosAntesDe)).addValue("maximo", maximo),
                Long.class);
    }

    /** O vigente mais antigo entre os criados antes do instante dado. Pula os que têm um pedido gravando agora. */
    List<Long> bloquearMaisAntigo(Instant criadosDesde, Instant criadosAntesDe) {
        return jdbc.queryForList("""
                select id from usuarios where visitante and criado_em >= :desde and criado_em < :limite
                order by criado_em, id limit 1 for update skip locked
                """, new MapSqlParameterSource("desde", Timestamp.from(criadosDesde))
                .addValue("limite", Timestamp.from(criadosAntesDe)), Long.class);
    }

    /** Aqui a pessoa pediu para sair, então espera o pedido em andamento. Vazio se não existe ou não é visitante. */
    List<Long> bloquear(Long usuarioId) {
        return jdbc.queryForList("select id from usuarios where id = :id and visitante for update",
                new MapSqlParameterSource("id", usuarioId), Long.class);
    }

    /**
     * Os visitantes já estão bloqueados. Contas, categorias e depois transações é a ordem da importação e da exclusão
     * de categoria. Com as duas primeiras bloqueadas, nenhum pedido em andamento grava algo novo no meio.
     */
    void excluir(List<Long> usuarios) {
        MapSqlParameterSource ids = new MapSqlParameterSource("ids", usuarios.toArray(Long[]::new));
        jdbc.query("select id from contas where usuario_id = any(:ids) order by id for update", ids, linha -> { });
        jdbc.query("select id from categorias where usuario_id = any(:ids) order by id for update", ids, linha -> { });
        for (String tabela : List.of("transacoes", "orcamentos", "regras", "metas", "perfis_de_importacao",
                "categorias", "contas")) {
            jdbc.update("delete from " + tabela + " where usuario_id = any(:ids)", ids);
        }
        jdbc.update("delete from usuarios where id = any(:ids) and visitante", ids);
    }

    private void gravarContas(List<DadosDeExemplo.Conta> contas, Long usuarioId, Instant criadoEm) {
        jdbc.update("""
                insert into contas (usuario_id, nome, tipo, criado_em)
                select :usuarioId, nome, tipo, :criadoEm
                from unnest(cast(:nomes as text[]), cast(:tipos as text[])) as dados (nome, tipo)
                """, comuns(usuarioId, criadoEm)
                .addValue("nomes", textos(contas, DadosDeExemplo.Conta::nome))
                .addValue("tipos", textos(contas, conta -> conta.tipo().name())));
    }

    private void gravarCategorias(Long usuarioId, Instant criadoEm) {
        jdbc.update("""
                insert into categorias (usuario_id, nome, criado_em)
                select :usuarioId, nome, :criadoEm from unnest(cast(:nomes as text[])) as dados (nome)
                """, comuns(usuarioId, criadoEm).addValue("nomes", CategoriaService.PADRAO.toArray(String[]::new)));
    }

    private void gravarRegras(List<DadosDeExemplo.Regra> regras, Long usuarioId, Instant criadoEm) {
        jdbc.update("""
                insert into regras (usuario_id, texto, texto_normalizado, categoria_id, prioridade, criado_em)
                select :usuarioId, texto, normalizado, c.id, prioridade, :criadoEm
                from unnest(cast(:textos as text[]), cast(:normalizados as text[]), cast(:categorias as text[]),
                    cast(:prioridades as integer[])) as dados (texto, normalizado, categoria, prioridade)
                join categorias c on c.usuario_id = :usuarioId and c.nome = dados.categoria
                """, comuns(usuarioId, criadoEm)
                .addValue("textos", textos(regras, DadosDeExemplo.Regra::texto))
                .addValue("normalizados", textos(regras, regra -> Textos.normalizar(regra.texto())))
                .addValue("categorias", textos(regras, DadosDeExemplo.Regra::categoria))
                .addValue("prioridades",
                        regras.stream().map(DadosDeExemplo.Regra::prioridade).toArray(Integer[]::new)));
    }

    private void gravarOrcamentos(List<DadosDeExemplo.Orcamento> orcamentos, Long usuarioId, Instant criadoEm) {
        jdbc.update("""
                insert into orcamentos (usuario_id, categoria_id, mes, limite_centavos, criado_em)
                select :usuarioId, c.id, mes, limite, :criadoEm
                from unnest(cast(:meses as date[]), cast(:categorias as text[]), cast(:limites as bigint[]))
                    as dados (mes, categoria, limite)
                join categorias c on c.usuario_id = :usuarioId and c.nome = dados.categoria
                """, comuns(usuarioId, criadoEm)
                .addValue("meses", textos(orcamentos, orcamento -> orcamento.mes().toString()))
                .addValue("categorias", textos(orcamentos, DadosDeExemplo.Orcamento::categoria))
                .addValue("limites", numeros(orcamentos, DadosDeExemplo.Orcamento::limiteCentavos)));
    }

    private void gravarMetas(List<DadosDeExemplo.Meta> metas, Long usuarioId, Instant criadoEm) {
        jdbc.update("""
                insert into metas (usuario_id, nome, valor_alvo_centavos, valor_guardado_centavos, prazo, criado_em)
                select :usuarioId, nome, alvo, guardado, prazo, :criadoEm
                from unnest(cast(:nomes as text[]), cast(:alvos as bigint[]), cast(:guardados as bigint[]),
                    cast(:prazos as date[])) as dados (nome, alvo, guardado, prazo)
                """, comuns(usuarioId, criadoEm)
                .addValue("nomes", textos(metas, DadosDeExemplo.Meta::nome))
                .addValue("alvos", numeros(metas, DadosDeExemplo.Meta::alvoCentavos))
                .addValue("guardados", numeros(metas, DadosDeExemplo.Meta::guardadoCentavos))
                .addValue("prazos", textos(metas, meta -> meta.prazo().toString())));
    }

    private void gravarTransacoes(List<DadosDeExemplo.Transacao> transacoes, Long usuarioId, Instant criadoEm) {
        jdbc.update("""
                insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada,
                    descricao_original, descricao_original_normalizada, valor_centavos, categoria_id,
                    categoria_manual, criado_em)
                select :usuarioId, conta.id, data, descricao, normalizada, descricao, normalizada, valor, c.id,
                    manual, :criadoEm
                from unnest(cast(:datas as date[]), cast(:descricoes as text[]), cast(:normalizadas as text[]),
                        cast(:valores as bigint[]), cast(:contas as text[]), cast(:categorias as text[]),
                        cast(:manuais as boolean[]))
                    with ordinality
                    as dados (data, descricao, normalizada, valor, conta, categoria, manual, ordem)
                join contas conta on conta.usuario_id = :usuarioId and conta.nome = dados.conta
                left join categorias c on c.usuario_id = :usuarioId and c.nome = dados.categoria
                order by ordem
                """, comuns(usuarioId, criadoEm)
                .addValue("datas", textos(transacoes, transacao -> transacao.data().toString()))
                .addValue("descricoes", textos(transacoes, DadosDeExemplo.Transacao::descricao))
                .addValue("normalizadas", textos(transacoes, transacao -> Textos.normalizar(transacao.descricao())))
                .addValue("valores", numeros(transacoes, DadosDeExemplo.Transacao::valorCentavos))
                .addValue("contas", textos(transacoes, DadosDeExemplo.Transacao::conta))
                .addValue("categorias", textos(transacoes, DadosDeExemplo.Transacao::categoria))
                .addValue("manuais", transacoes.stream().map(DadosDeExemplo.Transacao::manual).toArray(Boolean[]::new)));
    }

    private static MapSqlParameterSource comuns(Long usuarioId, Instant criadoEm) {
        return new MapSqlParameterSource("usuarioId", usuarioId).addValue("criadoEm", Timestamp.from(criadoEm));
    }

    private static <T> String[] textos(List<T> itens, Function<T, String> campo) {
        return itens.stream().map(campo).toArray(String[]::new);
    }

    private static <T> Long[] numeros(List<T> itens, Function<T, Long> campo) {
        return itens.stream().map(campo).toArray(Long[]::new);
    }
}
