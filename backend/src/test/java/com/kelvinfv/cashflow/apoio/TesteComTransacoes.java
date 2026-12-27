package com.kelvinfv.cashflow.apoio;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.comum.Textos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.mock.web.MockHttpServletResponse;

/** Dois usuários e atalhos para gravar dados direto no banco, sem passar pela API. */
public abstract class TesteComTransacoes extends TesteDeIntegracao {

    protected static final String CATEGORIAS = "/api/categorias";
    protected static final String REGRAS = "/api/regras";
    protected static final String TRANSACOES = "/api/transacoes";
    protected static final String CONTAS = "/api/contas";
    protected static final long ID_INEXISTENTE = Long.MAX_VALUE;
    protected static final LocalDate DIA = LocalDate.of(2031, 3, 10);

    protected Usuario ana;
    protected Usuario bia;
    protected String tokenAna;
    protected String tokenBia;

    @BeforeEach
    void criarAnaEBia() {
        ana = novoUsuario("ana@exemplo.test");
        bia = novoUsuario("bia@exemplo.test");
        tokenAna = tokenDe(ana);
        tokenBia = tokenDe(bia);
    }

    protected long novaConta(Usuario dono, String nome) {
        return inserir("insert into contas (usuario_id, nome, tipo, criado_em) values (?, ?, 'CORRENTE', now())",
                dono.getId(), nome);
    }

    protected long novaCategoria(Usuario dono, String nome) {
        return inserir("insert into categorias (usuario_id, nome, criado_em) values (?, ?, now())",
                dono.getId(), nome);
    }

    protected long novaRegra(Usuario dono, String texto, long categoria, int prioridade) {
        return inserir("insert into regras (usuario_id, texto, texto_normalizado, categoria_id, prioridade, criado_em) "
                + "values (?, ?, ?, ?, ?, now())",
                dono.getId(), texto, Textos.normalizar(texto), categoria, prioridade);
    }

    protected long novaTransacao(Usuario dono, long conta, String descricao, Long categoria, boolean manual) {
        return novaTransacao(dono, conta, DIA, descricao, -1000, categoria, manual);
    }

    protected long novaTransacao(Usuario dono, long conta, LocalDate data, String descricao, long valor,
            Long categoria, boolean manual) {
        String normalizada = Textos.normalizar(descricao);
        return inserir("insert into transacoes (usuario_id, conta_id, data, descricao, descricao_normalizada, "
                + "descricao_original, descricao_original_normalizada, valor_centavos, categoria_id, "
                + "categoria_manual, criado_em) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, now())",
                dono.getId(), conta, data, descricao, normalizada, descricao, normalizada, valor, categoria, manual);
    }

    protected Map<String, Object> linha(String tabela, long id) {
        return jdbc.queryForMap("select * from " + tabela + " where id = ?", id);
    }

    protected long contar(String tabela) {
        return jdbc.queryForObject("select count(*) from " + tabela, Long.class);
    }

    /** Todas as linhas de todas as tabelas, para conferir que um pedido recusado não mudou nada. */
    protected List<String> fotografiaDoBanco() {
        List<String> linhas = new ArrayList<>();
        for (String tabela : List.of("usuarios", "contas", "categorias", "regras", "transacoes")) {
            jdbc.queryForList("select to_jsonb(t)::text from " + tabela + " t order by id", String.class)
                    .forEach(linha -> linhas.add(tabela + " " + linha));
        }
        return linhas;
    }

    /** Como Map.of, mas aceita valores nulos. */
    protected static Map<String, Object> campos(Object... nomesEValores) {
        Map<String, Object> campos = new LinkedHashMap<>();
        for (int i = 0; i < nomesEValores.length; i += 2) {
            campos.put((String) nomesEValores[i], nomesEValores[i + 1]);
        }
        return campos;
    }

    protected static long idDe(MockHttpServletResponse resposta) throws Exception {
        return JsonPath.<Number>read(corpo(resposta), "$.id").longValue();
    }

    private long inserir(String sql, Object... valores) {
        return jdbc.queryForObject(sql + " returning id", Long.class, valores);
    }
}
