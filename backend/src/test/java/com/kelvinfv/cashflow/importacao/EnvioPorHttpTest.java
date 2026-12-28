package com.kelvinfv.cashflow.importacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import com.jayway.jsonpath.JsonPath;
import com.kelvinfv.cashflow.apoio.TesteComTransacoes;
import com.kelvinfv.cashflow.apoio.TesteDeIntegracao;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Com o Tomcat de verdade, em um contexto que só o LimiteComTomcatTest também usa. O MockMvc recebe as partes do
 * multipart já prontas, então não mostra os limites de tamanho, o envio sem Content-Length nem o tratamento do caminho.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = "cashflow.cors.origens=" + TesteDeIntegracao.ORIGEM_PERMITIDA)
class EnvioPorHttpTest extends TesteComTransacoes {

    private static final int UM_MB = 1024 * 1024;
    private static final int LIMITE_COMUM = 64 * 1024;
    private static final String MULTIPART = "multipart/form-data; boundary=limite";

    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @LocalServerPort
    private int porta;

    private long conta;

    @BeforeEach
    void criarConta() {
        conta = novaConta(ana, "Banco");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void deveAceitarArquivoDe1MbERecusarComUmByteAMais(boolean comContentLength) throws Exception {
        byte[] exato = arquivoDe1Mb();
        byte[] maior = comUmByteAMais(exato);

        problema413(enviar(IMPORTACOES + "/analise", maior, null, comContentLength));
        problema413(enviar(IMPORTACOES + "/previa", maior, dados(List.of()), comContentLength));
        problema413(enviar(IMPORTACOES, maior, dados(List.of()), comContentLength));
        assertThat(contar("transacoes")).isZero();

        HttpResponse<String> aceito = enviar(IMPORTACOES, exato, dados(List.of()), comContentLength);
        assertThat(aceito.statusCode()).as(aceito.body()).isEqualTo(201);
        assertThat(aceito.body()).isEqualTo("{\"gravadas\":4096,\"duplicadas\":0,\"erros\":0,\"ignoradas\":0}");
        assertThat(contar("transacoes")).isEqualTo(4_096);
    }

    /** O maior pedido legítimo: arquivo de 1 MB e 5.000 linhas para ignorar. */
    @Test
    void deveCaberNoLimiteOMaiorPedidoPossivel() throws Exception {
        List<Long> ignorar = LongStream.rangeClosed(1, 5_000).boxed().toList();

        HttpResponse<String> resposta = enviar(IMPORTACOES, arquivoDe1Mb(), dados(ignorar), true);

        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(201);
        assertThat(resposta.body()).contains("\"gravadas\":0,", "\"ignoradas\":4096");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void deveRecusarQuandoAsOutrasPartesSaoGrandesDemais(boolean comContentLength) throws Exception {
        String dados = dados(List.of()) + " ".repeat(UM_MB + 2 * LIMITE_COMUM);

        problema413(enviar(IMPORTACOES, extrato("01/12/2026;Feira;1,00"), dados, comContentLength));
        assertThat(contar("transacoes")).isZero();
    }

    /** O arquivo pode ter 1 MB, mas a parte JSON tem o limite do resto da API. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void deveLimitarAParteDadosA64Kb(boolean comContentLength) throws Exception {
        byte[] arquivo = extrato("01/12/2026;Feira;1,00");
        String dados = json(campos("contaId", conta, "layout", layout()));
        String exato = dados + " ".repeat(LIMITE_COMUM - dados.length());

        problema413(enviar(IMPORTACOES, arquivo, exato + " ", comContentLength));
        problema413(enviar(IMPORTACOES + "/previa", arquivo, exato + " ", comContentLength));
        problema413(enviar(IMPORTACOES + "/analise", arquivo, "{}" + " ".repeat(LIMITE_COMUM), comContentLength));
        assertThat(contar("transacoes")).isZero();
        assertThat(enviar(IMPORTACOES, arquivo, exato, comContentLength).statusCode()).isEqualTo(201);
    }

    /** Com o padrão do Tomcat (2 MB), a conexão caía antes de a resposta chegar a quem ainda estava enviando. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void deveEntregarARespostaMesmoComArquivoDe5Mb(boolean comContentLength) throws Exception {
        byte[] enorme = multipart(new byte[5 * UM_MB], dados(List.of()));

        for (String rota : List.of(IMPORTACOES + "/analise", IMPORTACOES, CONTAS)) {
            problema413(pedir("POST", rota, MULTIPART, enorme, comContentLength, tokenAna));
        }
        assertThat(pedir("POST", IMPORTACOES, MULTIPART, enorme, comContentLength, null).statusCode()).isEqualTo(401);
    }

    @ParameterizedTest
    @CsvSource({"/api/importacoes, multipart/form-data", "/api/importacoes/analise, multipart/form-data",
        "/api/contas, application/json", "/api/importacoes/perfis, application/json"})
    void deveDizerNo415OTipoQueARotaAceita(String rota, String aceito) throws Exception {
        HttpResponse<String> resposta =
                pedir("POST", rota, "text/plain", "x".getBytes(StandardCharsets.UTF_8), true, tokenAna);

        assertThat(resposta.statusCode()).isEqualTo(415);
        assertThat(JsonPath.<String>read(resposta.body(), "$.detail"))
                .isEqualTo("O tipo de conteúdo enviado não é aceito. Use " + aceito + ".");
    }

    /** O corpo prometido nunca é enviado: se a API tentasse lê-lo, a resposta não chegaria. */
    @ParameterizedTest
    @ValueSource(strings = {"/api/importacoes", "/api/importacoes/previa", "/api/importacoes/analise"})
    void deveDevolver401SemEsperarOArquivo(String rota) throws Exception {
        assertThat(primeiraLinhaSemEnviarOCorpo(rota, null, UM_MB)).startsWith("HTTP/1.1 401");
        assertThat(primeiraLinhaSemEnviarOCorpo(rota, "token-invalido", UM_MB)).startsWith("HTTP/1.1 401");
    }

    @Test
    void deveDevolver413SemEsperarOArquivoQuandoOContentLengthJaPassa() throws Exception {
        assertThat(primeiraLinhaSemEnviarOCorpo(IMPORTACOES, tokenAna, 50L * UM_MB)).startsWith("HTTP/1.1 413");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void deveDevolver401ComCorsMesmoComArquivoGrandeOuMalformado(boolean comContentLength) throws Exception {
        for (byte[] corpo : List.of(multipart(comUmByteAMais(arquivoDe1Mb()), dados(List.of())), new byte[] {1, 2})) {
            HttpResponse<String> resposta = pedir("POST", IMPORTACOES, MULTIPART, corpo, comContentLength, null);
            assertThat(resposta.statusCode()).isEqualTo(401);
            assertThat(resposta.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGEM_PERMITIDA);
            assertThat(resposta.headers().firstValue("WWW-Authenticate")).contains("Bearer");
            assertThat(JsonPath.<String>read(resposta.body(), "$.detail"))
                    .isEqualTo("Token ausente, inválido ou expirado.");
        }
        assertThat(contar("transacoes")).isZero();
    }

    /** O mesmo envio pequeno, que funciona nas rotas de arquivo, tem de dar 415 nas outras. */
    @ParameterizedTest
    @CsvSource({
        "POST, /api/auth/cadastro", "POST, /api/auth/login", "POST, /api/contas", "PUT, /api/contas/1",
        "POST, /api/categorias", "POST, /api/regras", "POST, /api/transacoes", "PUT, /api/transacoes/1",
        "POST, /api/importacoes/perfis", "PUT, /api/importacoes/perfis/1"
    })
    void deveRecusarMultipartNasOutrasRotas(String metodo, String rota) throws Exception {
        assertThat(pedir(metodo, rota, MULTIPART, envioPequeno(), true, tokenAna).statusCode()).isEqualTo(415);
        for (boolean comContentLength : List.of(true, false)) {
            problema413(pedir(metodo, rota, MULTIPART, envioAcimaDe64Kb(), comContentLength, tokenAna));
        }
    }

    /** Nas próprias rotas de arquivo, só POST com multipart/form-data ganha o limite maior. */
    @ParameterizedTest
    @CsvSource({
        "POST, application/json, 415",
        "POST, multipart/mixed; boundary=limite, 415",
        "POST, multipart/form-data-x; boundary=limite, 415",
        "POST, text/plain, 415",
        "PUT, multipart/form-data; boundary=limite, 405",
        "GET, multipart/form-data; boundary=limite, 405"
    })
    void naoDeveBurlarOLimiteComOutroTipoOuMetodo(String metodo, String tipo, int statusPequeno) throws Exception {
        assertThat(pedir(metodo, IMPORTACOES, tipo, envioPequeno(), true, tokenAna).statusCode())
                .isEqualTo(statusPequeno);
        for (boolean comContentLength : List.of(true, false)) {
            problema413(pedir(metodo, IMPORTACOES, tipo, envioAcimaDe64Kb(), comContentLength, tokenAna));
        }
        assertThat(contar("transacoes")).isZero();
    }

    /** Caminhos parecidos com os da importação: nenhum pode importar nem aceitar mais de 64 KB. */
    @ParameterizedTest
    @ValueSource(strings = {"/api/importacoes/", "//api/importacoes", "/api//importacoes", "/api/importacoes;a=b",
        "/api/importacoes/previa/", "/api/importacoes/previa;a=b", "/api/importacoes%2Fprevia", "/API/importacoes",
        "/api/importacoes%20", "/api/importacoes%00", "/api/importacoes.csv", "/api/importacoes/analise/1",
        "/api/importacoes%3Fa", "/api/importacoes/%2e%2e/contas", "/api/importacoes/perfis/previa"})
    void naoDeveBurlarOLimiteComVariacaoDoCaminho(String caminho) throws Exception {
        assertThat(pedir("POST", caminho, MULTIPART, envioPequeno(), true, tokenAna).statusCode())
                .isIn(400, 404, 405, 415);
        for (boolean comContentLength : List.of(true, false)) {
            for (String token : Arrays.asList(tokenAna, null)) {
                // 400 é o Tomcat ou o firewall do Spring Security, que recusam o caminho antes de ler o corpo.
                assertThat(pedir("POST", caminho, MULTIPART, envioAcimaDe64Kb(), comContentLength, token)
                        .statusCode()).isIn(400, 413);
            }
        }
        assertThat(contar("transacoes")).isZero();
    }

    /** Uma letra codificada é o mesmo caminho para o limite e para o Spring MVC, e a query não muda a rota. */
    @ParameterizedTest
    @ValueSource(strings = {"/api/importa%63oes", "/api/importacoes?a=b"})
    void deveTratarCaminhoEquivalenteComoARotaDeArquivo(String caminho) throws Exception {
        byte[] exato = multipart(arquivoDe1Mb(), dados(List.of()));
        byte[] maior = multipart(comUmByteAMais(arquivoDe1Mb()), dados(List.of()));

        assertThat(pedir("POST", caminho, MULTIPART, exato, true, null).statusCode()).isEqualTo(401);
        problema413(pedir("POST", caminho, MULTIPART, maior, true, tokenAna));
        assertThat(pedir("POST", caminho, MULTIPART, exato, true, tokenAna).statusCode()).isEqualTo(201);
    }

    @Test
    void deveAceitarOTipoComMaiusculasEAspas() throws Exception {
        assertThat(pedir("POST", IMPORTACOES, "Multipart/Form-Data; boundary=\"limite\"", envioPequeno(), true,
                tokenAna).statusCode()).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(strings = {MULTIPART, "multipart/form-data", "multipart/form-data; boundary=outro"})
    void deveDevolver400ParaEnvioMalformado(String tipo) throws Exception {
        byte[] inteiro = envioPequeno();
        byte[] cortado = Arrays.copyOf(inteiro, inteiro.length - 40);

        HttpResponse<String> resposta = pedir("POST", IMPORTACOES, tipo, cortado, true, tokenAna);

        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(400);
        assertThat(JsonPath.<String>read(resposta.body(), "$.title")).isEqualTo("Requisição inválida");
        assertThat(contar("transacoes")).isZero();
    }

    @Test
    void deveApontarAParteQueFaltou() throws Exception {
        HttpResponse<String> semDados = enviar(IMPORTACOES, extrato("01/12/2026;Feira;1,00"), null, true);
        // Sem o nome do arquivo, a parte é um campo de formulário comum.
        byte[] campoComum = "--limite\r\nContent-Disposition: form-data; name=\"arquivo\"\r\n\r\nx\r\n--limite--\r\n"
                .getBytes(StandardCharsets.UTF_8);
        HttpResponse<String> semArquivo =
                pedir("POST", IMPORTACOES + "/analise", MULTIPART, campoComum, true, tokenAna);

        assertThat(semDados.statusCode()).isEqualTo(400);
        assertThat(semDados.body()).contains("\"campo\":\"dados\"");
        assertThat(semArquivo.statusCode()).as(semArquivo.body()).isEqualTo(400);
        assertThat(semArquivo.body()).contains("\"campo\":\"arquivo\"");
    }

    private static void problema413(HttpResponse<String> resposta) {
        assertThat(resposta.statusCode()).as(resposta.body()).isEqualTo(413);
        assertThat(resposta.headers().firstValue("Content-Type").orElse("")).startsWith("application/problem+json");
        assertThat(resposta.headers().firstValue("Access-Control-Allow-Origin")).contains(ORIGEM_PERMITIDA);
        assertThat(JsonPath.<Integer>read(resposta.body(), "$.status")).isEqualTo(413);
        assertThat(JsonPath.<String>read(resposta.body(), "$.title")).isEqualTo("Conteúdo grande demais");
        assertThat(JsonPath.<String>read(resposta.body(), "$.detail")).isEqualTo("O conteúdo enviado é grande demais.");
    }

    private HttpResponse<String> enviar(String rota, byte[] arquivo, String dados, boolean comContentLength)
            throws Exception {
        return pedir("POST", rota, MULTIPART, multipart(arquivo, dados), comContentLength, tokenAna);
    }

    private HttpResponse<String> pedir(String metodo, String caminho, String tipo, byte[] corpo,
            boolean comContentLength, String token) throws Exception {
        // Com InputStream o tamanho é desconhecido, e o HttpClient envia em partes (chunked).
        BodyPublisher envio = comContentLength ? BodyPublishers.ofByteArray(corpo)
                : BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(corpo));
        HttpRequest.Builder pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                .timeout(Duration.ofSeconds(20)).method(metodo, envio)
                .header("Content-Type", tipo).header("Origin", ORIGEM_PERMITIDA);
        if (token != null) {
            pedido.header("Authorization", "Bearer " + token);
        }
        return http.send(pedido.build(), BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private String primeiraLinhaSemEnviarOCorpo(String rota, String token, long tamanho) throws Exception {
        try (Socket socket = new Socket("localhost", porta)) {
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write(("POST " + rota + " HTTP/1.1\r\nHost: localhost\r\n"
                    + (token == null ? "" : "Authorization: Bearer " + token + "\r\n")
                    + "Content-Type: " + MULTIPART + "\r\nContent-Length: " + tamanho + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
                    .readLine();
        }
    }

    private byte[] envioPequeno() {
        return multipart(extrato("01/12/2026;Feira;1,00"), json(campos("contaId", conta, "layout", layout())));
    }

    private static byte[] envioAcimaDe64Kb() {
        return multipart("x".repeat(LIMITE_COMUM).getBytes(StandardCharsets.UTF_8), null);
    }

    private static byte[] multipart(byte[] arquivo, String dados) {
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        corpo.writeBytes(("--limite\r\nContent-Disposition: form-data; name=\"arquivo\"; filename=\"extrato.csv\"\r\n"
                + "Content-Type: text/csv\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        corpo.writeBytes(arquivo);
        if (dados != null) {
            corpo.writeBytes(("\r\n--limite\r\nContent-Disposition: form-data; name=\"dados\"\r\n"
                    + "Content-Type: application/json\r\n\r\n" + dados).getBytes(StandardCharsets.UTF_8));
        }
        corpo.writeBytes("\r\n--limite--\r\n".getBytes(StandardCharsets.UTF_8));
        return corpo.toByteArray();
    }

    /** Para arquivoDe1Mb(), que não tem cabeçalho. */
    private String dados(List<Long> ignorar) {
        return json(campos("contaId", conta, "layout", layout("temCabecalho", false), "ignorar", ignorar));
    }

    /** 4.096 linhas diferentes de 256 bytes. */
    private static byte[] arquivoDe1Mb() {
        StringBuilder texto = new StringBuilder(UM_MB);
        for (int i = 0; i < 4_096; i++) {
            texto.append("01/12/2026;").append("%0239d".formatted(i)).append(";1,00\n");
        }
        byte[] arquivo = texto.toString().getBytes(StandardCharsets.US_ASCII);
        assertThat(arquivo).hasSize(UM_MB);
        return arquivo;
    }

    private static byte[] comUmByteAMais(byte[] arquivo) {
        byte[] maior = Arrays.copyOf(arquivo, arquivo.length + 1);
        maior[arquivo.length] = '\n';
        return maior;
    }
}
