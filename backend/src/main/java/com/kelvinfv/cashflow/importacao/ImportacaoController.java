package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.UsuarioLogado;
import com.kelvinfv.cashflow.limites.OrigemDoPedido;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Importação de extratos em CSV. As rotas que recebem arquivo precisam estar também em comum.EnvioDeArquivo, que
 * libera o multipart e o corpo maior só para elas. O nome do arquivo enviado não é usado.
 */
@RestController
public class ImportacaoController {

    private final ImportacaoService service;
    private final OrigemDoPedido origem;

    public ImportacaoController(ImportacaoService service, OrigemDoPedido origem) {
        this.service = service;
        this.origem = origem;
    }

    /** O @RequestBody aqui é só o do OpenAPI: faz o Swagger enviar a parte "dados" como JSON. */
    @PostMapping(path = "/api/importacoes/analise", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequestBody(content = @Content(encoding = @Encoding(name = "dados", contentType = "application/json")))
    public AnaliseResponse analisar(@RequestPart MultipartFile arquivo,
            @RequestPart(required = false) AnaliseRequest dados, @UsuarioLogado Long usuarioId,
            HttpServletRequest requisicao) {
        return service.analisar(bytesDe(arquivo), dados == null ? AnaliseRequest.NADA_FIXADO : dados, usuarioId,
                origem.de(requisicao));
    }

    @PostMapping(path = "/api/importacoes/previa", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequestBody(content = @Content(encoding = @Encoding(name = "dados", contentType = "application/json")))
    public PreviaResponse previa(@RequestPart MultipartFile arquivo, @Valid @RequestPart PreviaRequest dados,
            @UsuarioLogado Long usuarioId, HttpServletRequest requisicao) {
        return service.previa(bytesDe(arquivo), dados, usuarioId, origem.de(requisicao));
    }

    @PostMapping(path = "/api/importacoes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @RequestBody(content = @Content(encoding = @Encoding(name = "dados", contentType = "application/json")))
    public ImportacaoResponse importar(@RequestPart MultipartFile arquivo, @Valid @RequestPart ImportacaoRequest dados,
            @UsuarioLogado Long usuarioId, HttpServletRequest requisicao) {
        return service.importar(bytesDe(arquivo), dados, usuarioId, origem.de(requisicao));
    }

    private static Supplier<byte[]> bytesDe(MultipartFile arquivo) {
        return () -> {
            try {
                return arquivo.getBytes();
            } catch (IOException erro) {
                throw new UncheckedIOException(erro);
            }
        };
    }
}
