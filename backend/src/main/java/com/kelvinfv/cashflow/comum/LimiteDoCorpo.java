package com.kelvinfv.cashflow.comum;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Recusa com 413 qualquer corpo acima de 64 KB. Lê o corpo antes do resto da aplicação e conta os bytes
 * recebidos, porque o Content-Length pode não vir (chunked). Fica logo depois do CORS (veja SegurancaConfig).
 * Só ficam de fora as rotas que recebem arquivo: o corpo delas é lido depois da autenticação, com o limite do
 * multipart (veja EnvioDeArquivo).
 */
public class LimiteDoCorpo extends OncePerRequestFilter {

    public static final int MAXIMO_BYTES = 64 * 1024;

    private final HandlerExceptionResolver erros;

    public LimiteDoCorpo(HandlerExceptionResolver erros) {
        this.erros = erros;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requisicao) {
        return EnvioDeArquivo.recebidoPor(requisicao);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requisicao, HttpServletResponse resposta, FilterChain filtros)
            throws ServletException, IOException {
        boolean grande = requisicao.getContentLengthLong() > MAXIMO_BYTES;
        byte[] corpo;
        try {
            // Um byte além do limite basta para saber que passou, sem guardar o resto na memória.
            corpo = grande ? null : requisicao.getInputStream().readNBytes(MAXIMO_BYTES + 1);
        } catch (IOException erro) {
            // Acabou o prazo (veja PrazoDoCorpo), e o Tomcat já respondeu 408.
            if (resposta.isCommitted()) {
                return;
            }
            throw erro;
        }
        if (grande || corpo.length > MAXIMO_BYTES) {
            erros.resolveException(requisicao, resposta, null,
                    new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE));
            return;
        }
        filtros.doFilter(new RequisicaoLida(requisicao, corpo), resposta);
    }

    /** Entrega de novo, a quem vier depois, o corpo que o filtro já leu. */
    private static class RequisicaoLida extends HttpServletRequestWrapper {

        private final ServletInputStream corpo;

        RequisicaoLida(HttpServletRequest requisicao, byte[] bytes) {
            super(requisicao);
            this.corpo = new CorpoLido(bytes);
        }

        @Override
        public ServletInputStream getInputStream() {
            return corpo;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            String charset = getCharacterEncoding();
            return new BufferedReader(new InputStreamReader(corpo,
                    charset == null ? StandardCharsets.UTF_8.name() : charset));
        }
    }

    private static class CorpoLido extends ServletInputStream {

        private final ByteArrayInputStream bytes;

        CorpoLido(byte[] bytes) {
            this.bytes = new ByteArrayInputStream(bytes);
        }

        @Override
        public int read() {
            return bytes.read();
        }

        @Override
        public int read(byte[] destino, int inicio, int tamanho) {
            return bytes.read(destino, inicio, tamanho);
        }

        @Override
        public boolean isFinished() {
            return bytes.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener ouvinte) {
            throw new UnsupportedOperationException("Leitura assíncrona não é usada");
        }
    }
}
