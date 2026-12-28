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
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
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
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;

/** Ponto único de tradução de erros. Os filtros de segurança também passam por aqui (veja SegurancaConfig). */
@RestControllerAdvice
public class TratadorDeErros extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(TratadorDeErros.class);

    private static final String CAMPOS_INVALIDOS = "Um ou mais campos são inválidos.";

    @ExceptionHandler(NaoEncontradoException.class)
    public ResponseEntity<Object> naoEncontrado(NaoEncontradoException erro) {
        return responder(Problemas.criar(HttpStatus.NOT_FOUND, erro.getMessage()));
    }

    @ExceptionHandler(ConflitoException.class)
    public ResponseEntity<Object> conflito(ConflitoException erro) {
        return responder(Problemas.criar(HttpStatus.CONFLICT, erro.getMessage()));
    }

    @ExceptionHandler(CampoInvalidoException.class)
    public ResponseEntity<Object> campoInvalido(CampoInvalidoException erro) {
        return invalido(CAMPOS_INVALIDOS, List.of(new ErroCampo(erro.getCampo(), erro.getMessage())));
    }

    /** O tamanho excedido não passa por aqui: é MaxUploadSizeExceededException, que a classe mãe trata como 413. */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Object> envioMalformado() {
        return responder(Problemas.criar(HttpStatus.BAD_REQUEST, "O envio do arquivo está incompleto ou malformado."));
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Object> alteracaoSimultanea() {
        return responder(Problemas.criar(HttpStatus.CONFLICT,
                "O registro foi alterado ou excluído por outra operação. Recarregue e tente de novo."));
    }

    /** Esgotou o lock_timeout ou o PostgreSQL desfez um deadlock. */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<Object> dadosEmUso() {
        return responder(Problemas.criar(HttpStatus.CONFLICT,
                "Os dados estão em uso por outra operação. Tente de novo em instantes."));
    }

    @ExceptionHandler(QueryTimeoutException.class)
    public ResponseEntity<Object> tempoEsgotado() {
        return responder(Problemas.criar(HttpStatus.SERVICE_UNAVAILABLE,
                "A operação demorou demais e foi cancelada, sem alterar nada. Tente de novo mais tarde."));
    }

    @ExceptionHandler(ServicoOcupadoException.class)
    public ResponseEntity<Object> servicoOcupado(ServicoOcupadoException erro) {
        return responder(Problemas.criar(HttpStatus.SERVICE_UNAVAILABLE, erro.getMessage()));
    }

    @ExceptionHandler(MuitasTentativasException.class)
    public ResponseEntity<Object> muitasTentativas(MuitasTentativasException erro) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(erro.getSegundos()))
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(Problemas.criar(HttpStatus.TOO_MANY_REQUESTS, erro.getMessage()));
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
                // Falha de conversão (ex.: data malformada na URL) traz uma mensagem técnica em inglês.
                .map(campo -> new ErroCampo(campo.getField(),
                        campo.isBindingFailure() ? "Valor inválido." : campo.getDefaultMessage()))
                .sorted(Comparator.comparing(ErroCampo::campo).thenComparing(ErroCampo::mensagem))
                .toList();
        return invalido(CAMPOS_INVALIDOS, erros);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException erro, HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        // InputCoercionException é o número inteiro que não cabe no tipo do campo.
        if (erro.getCause() instanceof JacksonException formato && !formato.getPath().isEmpty()
                && (formato instanceof MismatchedInputException || formato instanceof InputCoercionException)) {
            String campo = formato.getPath().stream()
                    .map(parte -> parte.getPropertyName() != null
                            ? parte.getPropertyName() : "[" + parte.getIndex() + "]")
                    .collect(Collectors.joining("."));
            String mensagem = "Valor inválido.";
            if (formato instanceof InvalidFormatException conversao
                    && conversao.getTargetType() != null && conversao.getTargetType().isEnum()) {
                mensagem += Arrays.stream(conversao.getTargetType().getEnumConstants())
                        .map(valor -> ((Enum<?>) valor).name())
                        .collect(Collectors.joining(", ", " Valores aceitos: ", "."));
            }
            return invalido(CAMPOS_INVALIDOS, List.of(new ErroCampo(campo, mensagem)));
        }
        return responder(Problemas.criar(HttpStatus.BAD_REQUEST, "O corpo da requisição está ausente ou malformado."));
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestPart(
            MissingServletRequestPartException erro, HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        return invalido(CAMPOS_INVALIDOS,
                List.of(new ErroCampo(erro.getRequestPartName(), "Esta parte do envio é obrigatória.")));
    }

    /** Em um envio de arquivo já aceito, o tipo errado só pode ser o da parte "dados". */
    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException erro, HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        String detalhe = "O tipo de conteúdo enviado não é aceito. Use application/json.";
        if (erro.getSupportedMediaTypes().contains(MediaType.MULTIPART_FORM_DATA)) {
            detalhe = "O tipo de conteúdo enviado não é aceito. Use multipart/form-data.";
        } else if (EnvioDeArquivo.recebidoPor(((ServletWebRequest) requisicao).getRequest())) {
            detalhe = "A parte \"dados\" precisa ser enviada como application/json.";
        }
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(Problemas.criar(status, detalhe));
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
