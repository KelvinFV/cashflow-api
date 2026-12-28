package com.kelvinfv.cashflow.importacao;

/** Só uma linha foi recusada. A mensagem vira o "motivo" na prévia e nunca traz o conteúdo da linha. */
class LinhaInvalidaException extends RuntimeException {

    LinhaInvalidaException(String motivo) {
        // Sem stack trace: pode haver milhares de linhas inválidas, e só a mensagem interessa.
        super(motivo, null, false, false);
    }
}
