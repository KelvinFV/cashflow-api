package com.kelvinfv.cashflow.comum;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/** Monta os ProblemDetail com título e detalhe padrão em português. */
final class Problemas {

    private Problemas() {
    }

    static ProblemDetail criar(HttpStatusCode status, String detalhe) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setTitle(titulo(status));
        return problema;
    }

    static ProblemDetail criar(HttpStatusCode status) {
        return criar(status, switch (status.value()) {
            case 401 -> "Token ausente, inválido ou expirado.";
            case 403 -> "Você não tem permissão para esta operação.";
            case 404 -> "Recurso não encontrado.";
            case 405 -> "Este método HTTP não é aceito nesta rota.";
            case 406 -> "O formato de resposta pedido não está disponível.";
            case 408 -> "O envio demorou demais. Tente de novo.";
            case 413 -> "O conteúdo enviado é grande demais.";
            case 415 -> "O tipo de conteúdo enviado não é aceito.";
            default -> status.is5xxServerError()
                    ? "Ocorreu um erro inesperado. Tente novamente mais tarde."
                    : "A requisição não pôde ser processada.";
        });
    }

    private static String titulo(HttpStatusCode status) {
        return switch (status.value()) {
            case 401 -> "Não autenticado";
            case 403 -> "Acesso negado";
            case 404 -> "Não encontrado";
            case 405 -> "Método não permitido";
            case 406 -> "Formato não disponível";
            case 408 -> "Tempo esgotado";
            case 409 -> "Conflito";
            case 413 -> "Conteúdo grande demais";
            case 415 -> "Tipo de conteúdo não aceito";
            case 429 -> "Muitas tentativas";
            case 503 -> "Serviço indisponível";
            default -> status.is5xxServerError() ? "Erro interno" : "Requisição inválida";
        };
    }
}
