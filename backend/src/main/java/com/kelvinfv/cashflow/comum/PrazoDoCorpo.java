package com.kelvinfv.cashflow.comum;

import com.kelvinfv.cashflow.limites.Origem;
import com.kelvinfv.cashflow.limites.OrigemDoPedido;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.apache.catalina.connector.Request;
import org.apache.catalina.connector.Response;
import org.apache.catalina.valves.ValveBase;
import org.apache.coyote.ActionCode;
import org.apache.coyote.InputBuffer;
import org.apache.tomcat.util.net.ApplicationBufferHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

/**
 * Dá um prazo para o corpo inteiro de cada pedido, maior nas rotas de arquivo. O connection-timeout do Tomcat vale para
 * cada leitura, então quem manda um byte por segundo prenderia a thread por horas, e trinta assim param a API. Para uma
 * pessoa não renovar as trinta sem parar, cada endereço e cada /48 de IPv6 também só podem ter alguns pedidos com corpo ao mesmo tempo.
 * Contra muitos endereços juntos, esta aplicação não tem defesa: é papel do proxy.
 *
 * <p>Fica no Tomcat, e não em um filtro, porque depois da resposta ele ainda lê o que sobrou do corpo, sem prazo. Aqui
 * essa sobra também é lida com prazo, sempre o menor: um envio recusado por falta de token não ganha o de arquivo.
 */
@Component
class PrazoDoCorpo implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    private final Duration prazo;
    private final Duration prazoDoArquivo;
    private final int maximoPorOrigem;
    private final int maximoPorRede;
    private final long maximoDescartado;
    private final OrigemDoPedido origem;
    private final Map<String, Integer> emAndamento = new HashMap<>();

    PrazoDoCorpo(@Value("${cashflow.corpo.prazo}") Duration prazo,
            @Value("${cashflow.corpo.prazo-do-arquivo}") Duration prazoDoArquivo,
            @Value("${cashflow.corpo.por-origem}") int maximoPorOrigem,
            @Value("${cashflow.corpo.por-rede}") int maximoPorRede,
            @Value("${server.tomcat.max-swallow-size}") DataSize maximoDescartado, OrigemDoPedido origem) {
        this.prazo = prazo;
        this.prazoDoArquivo = prazoDoArquivo;
        this.maximoPorOrigem = maximoPorOrigem;
        this.maximoPorRede = maximoPorRede;
        this.origem = origem;
        this.maximoDescartado = maximoDescartado.toBytes();
    }

    @Override
    public void customize(TomcatServletWebServerFactory servidor) {
        servidor.addEngineValves(new ValvulaDoPrazo());
    }

    /** Sem Content-Length, o corpo vem em partes (chunked). */
    private static boolean temCorpo(Request requisicao) {
        return requisicao.getContentLengthLong() > 0 || requisicao.getHeader("Transfer-Encoding") != null;
    }

    /** As duas contas juntas, para um recusado não ocupar lugar em nenhuma. */
    private boolean ocupar(Origem cliente) {
        synchronized (emAndamento) {
            if (emAndamento.getOrDefault(cliente.endereco(), 0) >= maximoPorOrigem
                    || emAndamento.getOrDefault(cliente.rede(), 0) >= maximoPorRede) {
                return false;
            }
            emAndamento.merge(cliente.endereco(), 1, Integer::sum);
            if (cliente.rede() != null) {
                emAndamento.merge(cliente.rede(), 1, Integer::sum);
            }
            return true;
        }
    }

    private void liberar(Origem cliente) {
        synchronized (emAndamento) {
            emAndamento.computeIfPresent(cliente.endereco(), (chave, usados) -> usados == 1 ? null : usados - 1);
            if (cliente.rede() != null) {
                emAndamento.computeIfPresent(cliente.rede(), (chave, usados) -> usados == 1 ? null : usados - 1);
            }
        }
    }

    private class ValvulaDoPrazo extends ValveBase {

        ValvulaDoPrazo() {
            super(true);
        }

        @Override
        public void invoke(Request requisicao, Response resposta) throws IOException, ServletException {
            if (!temCorpo(requisicao)) {
                getNext().invoke(requisicao, resposta);
                return;
            }
            Origem cliente = origem.de(requisicao);
            if (cliente.compartilhada()) {
                comPrazo(requisicao, resposta);
                return;
            }
            if (!ocupar(cliente)) {
                resposta.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
                resposta.finishResponse();
                requisicao.getCoyoteRequest().action(ActionCode.CLOSE_NOW,
                        new IOException("Pedidos demais ao mesmo tempo"));
                return;
            }
            try {
                comPrazo(requisicao, resposta);
            } finally {
                liberar(cliente);
            }
        }

        private void comPrazo(Request requisicao, Response resposta) throws IOException, ServletException {
            org.apache.coyote.Request interna = requisicao.getCoyoteRequest();
            InputBuffer original = interna.getInputBuffer();
            LeituraComPrazo leitura = new LeituraComPrazo(original);
            leitura.limitar(EnvioDeArquivo.recebidoPor(requisicao) ? prazoDoArquivo : prazo);
            interna.setInputBuffer(leitura);
            try {
                getNext().invoke(requisicao, resposta);
                resposta.finishResponse();
                if (!leitura.acabou()) {
                    leitura.limitar(prazo);
                }
                descartarSobra(interna);
            } catch (SocketTimeoutException erro) {
                // Fechar é obrigatório: em uma conexão reaproveitada, a sobra seria lida como outro pedido.
                interna.action(ActionCode.CLOSE_NOW, erro);
            } finally {
                // O Tomcat usa este mesmo objeto no próximo pedido da conexão.
                interna.setInputBuffer(original);
            }
        }

        private void descartarSobra(org.apache.coyote.Request interna) throws IOException {
            Descarte descarte = new Descarte();
            long lidos = 0;
            int bytes;
            while ((bytes = interna.doRead(descarte)) >= 0) {
                lidos += bytes;
                if (lidos > maximoDescartado) {
                    throw new SocketTimeoutException("Sobra grande demais para descartar");
                }
            }
        }
    }

    /** Confere o prazo só quando chegam bytes: um pedido demorado, mas já lido inteiro, não é cortado. */
    private static class LeituraComPrazo implements InputBuffer {

        private final InputBuffer original;
        private long fim;

        LeituraComPrazo(InputBuffer original) {
            this.original = original;
        }

        boolean acabou() {
            return System.nanoTime() - fim > 0;
        }

        void limitar(Duration prazo) {
            fim = System.nanoTime() + prazo.toNanos();
        }

        @Override
        public int doRead(ApplicationBufferHandler destino) throws IOException {
            int bytes = original.doRead(destino);
            if (bytes > 0 && acabou()) {
                throw new SocketTimeoutException("O corpo do pedido demorou demais para chegar");
            }
            return bytes;
        }

        @Override
        public int available() {
            return original.available();
        }
    }

    private static class Descarte implements ApplicationBufferHandler {

        private ByteBuffer bytes = ByteBuffer.allocate(0);

        @Override
        public void setByteBuffer(ByteBuffer bytes) {
            this.bytes = bytes;
        }

        @Override
        public ByteBuffer getByteBuffer() {
            return bytes;
        }

        @Override
        public void expand(int tamanho) {
        }
    }
}
