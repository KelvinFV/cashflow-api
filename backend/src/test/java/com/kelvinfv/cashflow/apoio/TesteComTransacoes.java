package com.kelvinfv.cashflow.apoio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.auth.Usuario;
import com.kelvinfv.cashflow.comum.Textos;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/** Dois usuários e atalhos para gravar dados direto no banco, sem passar pela API. */
public abstract class TesteComTransacoes extends TesteDeIntegracao {

    protected static final String CATEGORIAS = "/api/categorias";
    protected static final String REGRAS = "/api/regras";
    protected static final String TRANSACOES = "/api/transacoes";
    protected static final String CONTAS = "/api/contas";
    protected static final String IMPORTACOES = "/api/importacoes";
    protected static final String PERFIS = IMPORTACOES + "/perfis";
    protected static final String ORCAMENTOS = "/api/orcamentos";
    protected static final String METAS = "/api/metas";
    protected static final String RELATORIOS = "/api/relatorios";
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

    protected long novoPerfil(Usuario dono, String nome) {
        return inserir("insert into perfis_de_importacao (usuario_id, nome, separador, separador_decimal, "
                + "tem_cabecalho, coluna_data, coluna_descricao, coluna_valor, inverter_sinal, cabecalho, "
                + "criado_em) values (?, ?, 'PONTO_E_VIRGULA', 'VIRGULA', true, 0, 1, 2, false, "
                + "array['data', 'descricao', 'valor'], now())", dono.getId(), nome);
    }

    /** O mês é o primeiro dia dele. */
    protected long novoOrcamento(Usuario dono, long categoria, LocalDate mes, long limite) {
        return inserir("insert into orcamentos (usuario_id, categoria_id, mes, limite_centavos, criado_em) "
                + "values (?, ?, ?, ?, now())", dono.getId(), categoria, mes, limite);
    }

    protected long novaMeta(Usuario dono, String nome, long alvo, long guardado, LocalDate prazo) {
        return inserir("insert into metas (usuario_id, nome, valor_alvo_centavos, valor_guardado_centavos, prazo, "
                + "criado_em) values (?, ?, ?, ?, ?, now())", dono.getId(), nome, alvo, guardado, prazo);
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
        for (String tabela : List.of("usuarios", "contas", "categorias", "regras", "transacoes",
                "perfis_de_importacao", "orcamentos", "metas")) {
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

    /** Envia um arquivo e, se "dados" não for nulo, a parte JSON que o acompanha. */
    protected MockHttpServletResponse enviarArquivo(String rota, byte[] arquivo, Map<String, ?> dados, String token)
            throws Exception {
        return executar(arquivo(rota, arquivo, dados, token));
    }

    protected MockMultipartHttpServletRequestBuilder arquivo(String rota, byte[] arquivo, Map<String, ?> dados,
            String token) {
        MockMultipartHttpServletRequestBuilder pedido = multipart(rota)
                .file(new MockMultipartFile("arquivo", "extrato.csv", "text/csv", arquivo));
        if (dados != null) {
            pedido.file(new MockMultipartFile("dados", "", MediaType.APPLICATION_JSON_VALUE,
                    json(dados).getBytes(StandardCharsets.UTF_8)));
        }
        return pedido.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    /** Colunas data;descrição;valor, com cabeçalho e vírgula decimal. As trocas são pares de nome e valor. */
    protected static Map<String, Object> layout(Object... trocas) {
        Map<String, Object> layout = campos("separador", "PONTO_E_VIRGULA", "decimal", "VIRGULA", "temCabecalho", true,
                "colunaData", 0, "colunaDescricao", 1, "colunaValor", 2, "colunaDebito", null, "colunaCredito", null,
                "inverterSinal", false);
        layout.putAll(campos(trocas));
        return layout;
    }

    /** O corpo para salvar um perfil: com o cabeçalho de extrato(), se o layout disser que há um. */
    protected static Map<String, Object> perfil(String nome, Map<String, Object> layout) {
        return campos("nome", nome, "layout", layout, "cabecalho",
                Boolean.FALSE.equals(layout.get("temCabecalho")) ? null : List.of("data", "descricao", "valor"));
    }

    /** Um extrato no formato de layout(), com o cabeçalho na linha 1 do arquivo. */
    protected static byte[] extrato(String... linhas) {
        return ("data;descricao;valor\n" + String.join("\n", linhas)).getBytes(StandardCharsets.UTF_8);
    }

    protected static byte[] exemplo(String nome) throws IOException {
        return Files.readAllBytes(Path.of("..", "samples", nome));
    }

    protected static long idDe(MockHttpServletResponse resposta) throws Exception {
        return JsonPath.<Number>read(corpo(resposta), "$.id").longValue();
    }

    private long inserir(String sql, Object... valores) {
        return jdbc.queryForObject(sql + " returning id", Long.class, valores);
    }
}
