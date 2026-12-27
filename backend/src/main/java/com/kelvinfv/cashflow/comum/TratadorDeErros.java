package com.kelvinfv.cashflow.comum;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.exc.InvalidFormatException;

/** Ponto único de tradução de erros. Os filtros de segurança também passam por aqui (veja SegurancaConfig). */
@RestControllerAdvice
public class TratadorDeErros extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(TratadorDeErros.class);

    @ExceptionHandler(NaoEncontradoException.class)
    public ResponseEntity<Object> naoEncontrado(NaoEncontradoException erro) {
        return responder(Problemas.criar(HttpStatus.NOT_FOUND, erro.getMessage()));
    }

    @ExceptionHandler(ConflitoException.class)
    public ResponseEntity<Object> conflito(ConflitoException erro) {
        return responder(Problemas.criar(HttpStatus.CONFLICT, erro.getMessage()));
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Object> alteracaoSimultanea() {
        return responder(Problemas.criar(HttpStatus.CONFLICT,
                "O registro foi alterado ou excluído por outra operação. Recarregue e tente de novo."));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Object> credenciaisInvalidas() {
        return responder(Problemas.criar(HttpStatus.UNAUTHORIZED, "E-mail ou senha inválidos."));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Object> naoAutenticado() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(Problemas.criar(HttpStatus.UNAUTHORIZED));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> acessoNegado() {
        return responder(Problemas.criar(HttpStatus.FORBIDDEN));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> inesperado(Exception erro, HttpServletRequest requisicao) {
        LOG.error("Erro inesperado em {} {}", requisicao.getMethod(), requisicao.getRequestURI(), erro);
        return responder(Problemas.criar(HttpStatus.INTERNAL_SERVER_ERROR));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException erro, HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        List<ErroCampo> erros = erro.getBindingResult().getFieldErrors().stream()
                .map(campo -> new ErroCampo(campo.getField(), campo.getDefaultMessage()))
                .sorted(Comparator.comparing(ErroCampo::campo).thenComparing(ErroCampo::mensagem))
                .toList();
        return invalido("Um ou mais campos são inválidos.", erros);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException erro, HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        if (erro.getCause() instanceof InvalidFormatException formato
                && formato.getTargetType() != null && formato.getTargetType().isEnum()) {
            String campo = formato.getPath().stream()
                    .map(parte -> parte.getPropertyName() != null
                            ? parte.getPropertyName() : "[" + parte.getIndex() + "]")
                    .collect(Collectors.joining("."));
            String aceitos = Arrays.stream(formato.getTargetType().getEnumConstants())
                    .map(valor -> ((Enum<?>) valor).name())
                    .collect(Collectors.joining(", "));
            return invalido("Um ou mais campos são inválidos.",
                    List.of(new ErroCampo(campo, "Valor inválido. Valores aceitos: " + aceitos + ".")));
        }
        return responder(Problemas.criar(HttpStatus.BAD_REQUEST, "O corpo da requisição está ausente ou malformado."));
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException erro, HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        String nome = erro instanceof MethodArgumentTypeMismatchException argumento
                ? argumento.getName() : erro.getPropertyName();
        return responder(Problemas.criar(HttpStatus.BAD_REQUEST, "O valor do parâmetro '" + nome + "' é inválido."));
    }

    /** Demais erros do Spring MVC (rota inexistente, método errado, tipo de conteúdo...), que viriam em inglês. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception erro, Object corpo, HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        if (status.is5xxServerError()) {
            LOG.error("Erro inesperado em {}", requisicao.getDescription(false), erro);
        }
        HttpHeaders novos = new HttpHeaders();
        novos.putAll(headers);
        novos.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return super.handleExceptionInternal(erro, Problemas.criar(status), novos, status, requisicao);
    }

    private static ResponseEntity<Object> invalido(String detalhe, List<ErroCampo> erros) {
        ProblemDetail problema = Problemas.criar(HttpStatus.BAD_REQUEST, detalhe);
        problema.setProperty("erros", erros);
        return responder(problema);
    }

    private static ResponseEntity<Object> responder(ProblemDetail problema) {
        return ResponseEntity.status(problema.getStatus())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problema);
    }
}
