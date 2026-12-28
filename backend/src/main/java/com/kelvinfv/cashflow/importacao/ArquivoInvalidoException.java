package com.kelvinfv.cashflow.importacao;

import com.kelvinfv.cashflow.comum.CampoInvalidoException;

/** O arquivo inteiro foi recusado. A mensagem nunca traz o conteúdo dele. */
class ArquivoInvalidoException extends CampoInvalidoException {

    ArquivoInvalidoException(String mensagem) {
        super("arquivo", mensagem);
    }
}
