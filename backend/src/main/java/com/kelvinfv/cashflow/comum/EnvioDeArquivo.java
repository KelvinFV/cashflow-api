package com.kelvinfv.cashflow.comum;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.util.stream.Stream;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.MultipartResolver;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;

/**
 * Diz quais requisições podem trazer arquivo. O LimiteDoCorpo e o multipart usam esta mesma resposta, então uma rota
 * nunca fica com o limite maior sem ser de arquivo. O caminho é comparado como no Spring MVC (PathPattern): só passa
 * daqui o que chega mesmo aos métodos do ImportacaoController. O tamanho máximo do arquivo está em application.yml.
 */
@Configuration
public class EnvioDeArquivo {

    private static final RequestMatcher ROTAS = new OrRequestMatcher(
            Stream.of("/api/importacoes/analise", "/api/importacoes/previa", "/api/importacoes")
                    .map(rota -> (RequestMatcher) PathPatternRequestMatcher.withDefaults()
                            .matcher(HttpMethod.POST, rota))
                    .toList());

    static boolean recebidoPor(HttpServletRequest requisicao) {
        return multipart(requisicao.getContentType()) && ROTAS.matches(requisicao);
    }

    private static boolean multipart(String tipo) {
        try {
            return tipo != null && MediaType.MULTIPART_FORM_DATA.equalsTypeAndSubtype(MediaType.parseMediaType(tipo));
        } catch (InvalidMediaTypeException erro) {
            return false;
        }
    }

    /** O limite de 1 MB é para o arquivo. As outras partes são JSON e têm o mesmo limite do resto da API. */
    private static void conferirOutrasPartes(HttpServletRequest envio) {
        try {
            for (Part parte : envio.getParts()) {
                if (!parte.getName().equals("arquivo") && parte.getSize() > LimiteDoCorpo.MAXIMO_BYTES) {
                    throw new MaxUploadSizeExceededException(LimiteDoCorpo.MAXIMO_BYTES);
                }
            }
        } catch (IOException | ServletException erro) {
            throw new MultipartException("Não foi possível ler as partes do envio", erro);
        }
    }

    /** Substitui o do Spring Boot, que tentaria ler multipart em qualquer rota. O DispatcherServlet procura este nome. */
    @Bean
    public MultipartResolver multipartResolver() {
        return new StandardServletMultipartResolver() {
            @Override
            public boolean isMultipart(HttpServletRequest requisicao) {
                return recebidoPor(requisicao);
            }

            @Override
            public MultipartHttpServletRequest resolveMultipart(HttpServletRequest requisicao) {
                MultipartHttpServletRequest envio = super.resolveMultipart(requisicao);
                conferirOutrasPartes(envio);
                return envio;
            }
        };
    }
}
