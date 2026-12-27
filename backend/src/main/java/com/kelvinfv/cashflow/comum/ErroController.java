package com.kelvinfv.cashflow.comum;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Erros que acontecem fora do Spring MVC (ex.: URL recusada pelo firewall do Spring Security). */
@Hidden
@RestController
public class ErroController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<ProblemDetail> erro(HttpServletRequest requisicao) {
        HttpStatusCode status = requisicao.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) instanceof Integer codigo
                ? HttpStatusCode.valueOf(codigo) : HttpStatus.NOT_FOUND;
        ProblemDetail problema = Problemas.criar(status);
        if (requisicao.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String uri) {
            problema.setInstance(URI.create(uri));
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problema);
    }
}
