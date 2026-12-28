package com.kelvinfv.cashflow.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.kelvinfv.cashflow.limites.LimitesProperties;
import com.kelvinfv.cashflow.limites.OrigemDoPedido;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.util.unit.DataSize;

/** Um Tomcat só com a válvula: prazo de 1 s, ou 4 s para arquivo, dois pedidos por origem, três por rede e
 * descarte de até 100 KB. */
@Timeout(30)
class PrazoDoCorpoTest {

    private static final String CABECALHO = "CF-Connecting-IP";

    private WebServer servidor;

    @BeforeEach
    void subirComUmaThread() {
        subir(1);
    }

    private void subir(int threads) {
        TomcatServletWebServerFactory fabrica = new TomcatServletWebServerFactory(0);
        new PrazoDoCorpo(Duration.ofSeconds(1), Duration.ofSeconds(4), 2, 3, DataSize.ofKilobytes(100),
                new OrigemDoPedido(new LimitesProperties(CABECALHO, null, null, null, null))).customize(fabrica);
        fabrica.addConnectorCustomizers(conector -> {
            conector.setProperty("maxThreads", Integer.toString(threads));
            conector.setProperty("minSpareThreads", "1");
            conector.setProperty("maxSwallowSize", "10000000");
        });
        servidor = fabrica.getWebServer(
                new ServletRegistrationBean<>(new Le(), "/le", "/api/importacoes"), new ServletRegistrationBean<>(new Recusa(), "/recusa"));
        servidor.start();
    }

    @AfterEach
    void parar() {
        servidor.stop();
    }

    /** Um byte a cada 100 ms: cada leitura é rápida, e só o prazo total pega. */
    @ParameterizedTest
    @ValueSource(strings = {"/le", "/recusa"})
    void deveFecharEAtenderOsOutrosQuandoOCorpoVemDevagar(String rota) throws Exception {
        try (Socket lento = new Socket("localhost", servidor.getPort())) {
            pedir(lento, rota, 100_000);
            Thread envio = Thread.startVirtualThread(() -> gotejar(lento));

            try (Socket outro = new Socket("localhost", servidor.getPort())) {
                outro.setSoTimeout(5_000);
                pedir(outro, "/le", 0);
                assertThat(leitor(outro).readLine()).as("a única thread voltou").startsWith("HTTP/1.1 200");
            }
            envio.join(5_000);
            assertThat(envio.isAlive()).as("a conexão lenta foi fechada").isFalse();
        }
    }

    /** Só com o tipo de arquivo, na rota de arquivo, o prazo é o maior. A sobra de um recusado não ganha esse prazo. */
    @Test
    void deveDarMaisTempoSoAoEnvioDeArquivo() throws Exception {
        assertThat(segundosAteFechar("/api/importacoes", "multipart/form-data; boundary=x")).isBetween(3.5, 7.0);
        assertThat(segundosAteFechar("/api/importacoes", "application/json")).isLessThan(3.0);
        assertThat(segundosAteFechar("/le", "multipart/form-data; boundary=x")).isLessThan(3.0);
        assertThat(segundosAteFechar("/recusa", "multipart/form-data; boundary=x")).isLessThan(3.0);
    }

    private double segundosAteFechar(String rota, String tipo) throws Exception {
        try (Socket lento = new Socket("localhost", servidor.getPort())) {
            long inicio = System.nanoTime();
            pedir(lento, rota, 100_000, "Content-Type: " + tipo);
            gotejar(lento);
            return (System.nanoTime() - inicio) / 1e9;
        }
    }

    /** Cinco threads e dois envios lentos do mesmo endereço: o terceiro é recusado na hora, e os outros não. */
    @Test
    void deveLimitarOsPedidosComCorpoDeUmEndereco() throws Exception {
        servidor.stop();
        subir(5);
        String casa = CABECALHO + ": 203.0.113.5";
        try (Socket um = new Socket("localhost", servidor.getPort());
                Socket dois = new Socket("localhost", servidor.getPort())) {
            pedir(um, "/le", 1_000, casa);
            pedir(dois, "/le", 1_000, casa);
            Thread.sleep(300);

            assertThat(status(10, casa)).contains("503");
            assertThat(status(0, casa)).as("sem corpo").contains("200");
            assertThat(status(10, CABECALHO + ": 198.51.100.7")).contains("200");
            for (int i = 0; i < 3; i++) {
                assertThat(status(10, "X-Outro: 1")).as("origem compartilhada").contains("200");
            }
        }
        await().atMost(Duration.ofSeconds(5)).until(() -> status(10, casa).contains("200"));
    }

    /** Três /64 do mesmo /48, com um envio cada: nenhum passou do próprio limite, mas a rede sim. */
    @Test
    void deveLimitarOsPedidosComCorpoDeUmaRedeIpv6() throws Exception {
        servidor.stop();
        subir(6);
        String quarto = CABECALHO + ": 2001:db8:1:4::1";
        try (Socket um = new Socket("localhost", servidor.getPort());
                Socket dois = new Socket("localhost", servidor.getPort());
                Socket tres = new Socket("localhost", servidor.getPort())) {
            pedir(um, "/le", 1_000, CABECALHO + ": 2001:db8:1:1::1");
            pedir(dois, "/le", 1_000, CABECALHO + ": 2001:db8:1:2::1");
            pedir(tres, "/le", 1_000, CABECALHO + ": 2001:db8:1:3::1");
            Thread.sleep(300);

            assertThat(status(10, quarto)).contains("503");
            assertThat(status(10, CABECALHO + ": 2001:db8:2:4::1")).as("outra rede").contains("200");
        }
        await().atMost(Duration.ofSeconds(5)).until(() -> status(10, quarto).contains("200"));
    }

    private String status(int tamanho, String cabecalho) throws IOException {
        try (Socket socket = new Socket("localhost", servidor.getPort())) {
            socket.setSoTimeout(5_000);
            pedir(socket, "/le", tamanho, cabecalho);
            socket.getOutputStream().write(new byte[tamanho]);
            return leitor(socket).readLine();
        }
    }

    @Test
    void deveManterAConexaoQuandoOCorpoChegaNoPrazo() throws Exception {
        try (Socket socket = new Socket("localhost", servidor.getPort())) {
            socket.setSoTimeout(5_000);
            BufferedReader leitor = leitor(socket);
            for (String rota : new String[] {"/le", "/recusa", "/le"}) {
                pedir(socket, rota, 50_000);
                socket.getOutputStream().write(new byte[50_000]);
                assertThat(leitor.readLine()).startsWith(rota.equals("/le") ? "HTTP/1.1 200" : "HTTP/1.1 422");
                while (!leitor.readLine().isEmpty()) {
                    // Pula os cabeçalhos. As respostas não têm corpo.
                }
            }
        }
    }

    /** Um pedido demorado, mas lido inteiro, não é cortado. */
    @Test
    void naoDeveCortarPedidoDemoradoJaLido() throws Exception {
        try (Socket socket = new Socket("localhost", servidor.getPort())) {
            socket.setSoTimeout(5_000);
            BufferedReader leitor = leitor(socket);
            for (int i = 0; i < 2; i++) {
                pedir(socket, "/le?demora", 10);
                socket.getOutputStream().write(new byte[10]);
                assertThat(leitor.readLine()).startsWith("HTTP/1.1 200");
                while (!leitor.readLine().isEmpty()) {
                    // Pula os cabeçalhos.
                }
            }
        }
    }

    @Test
    void deveFecharQuandoASobraPassaDoLimite() throws Exception {
        try (Socket socket = new Socket("localhost", servidor.getPort())) {
            socket.setSoTimeout(5_000);
            pedir(socket, "/recusa", 1_000_000_000);
            Thread envio = Thread.startVirtualThread(() -> {
                try {
                    while (true) {
                        socket.getOutputStream().write(new byte[10_000]);
                    }
                } catch (IOException erro) {
                    // O servidor fechou a conexão.
                }
            });
            envio.join(5_000);
            assertThat(envio.isAlive()).isFalse();
        }
    }

    private static void gotejar(Socket socket) {
        try {
            while (true) {
                socket.getOutputStream().write('a');
                Thread.sleep(100);
            }
        } catch (IOException | InterruptedException erro) {
            // O servidor fechou a conexão.
        }
    }

    private static void pedir(Socket socket, String rota, int tamanho) throws IOException {
        pedir(socket, rota, tamanho, "Content-Type: application/octet-stream");
    }

    private static void pedir(Socket socket, String rota, int tamanho, String cabecalho) throws IOException {
        socket.getOutputStream().write(("POST " + rota + " HTTP/1.1\r\nHost: localhost\r\n" + cabecalho
                + "\r\nContent-Length: " + tamanho
                + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    }

    private static BufferedReader leitor(Socket socket) throws IOException {
        return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
    }

    private static class Le extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest requisicao, HttpServletResponse resposta) throws IOException {
            requisicao.getInputStream().readAllBytes();
            if (requisicao.getQueryString() != null) {
                try {
                    Thread.sleep(1_200);
                } catch (InterruptedException erro) {
                    Thread.currentThread().interrupt();
                }
            }
            resposta.setContentLength(0);
        }
    }

    /** Responde sem ler o corpo, como o 401. */
    private static class Recusa extends HttpServlet {
        @Override
        protected void doPost(HttpServletRequest requisicao, HttpServletResponse resposta) {
            resposta.setStatus(422);
            resposta.setContentLength(0);
        }
    }
}
