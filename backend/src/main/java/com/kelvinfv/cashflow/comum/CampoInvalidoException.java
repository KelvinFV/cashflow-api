package com.kelvinfv.cashflow.comum;

/** Valor recusado por uma regra que as anotações de validação não expressam. Vira 400 com o campo indicado. */
public class CampoInvalidoException extends RuntimeException {

    private final String campo;

    public CampoInvalidoException(String campo, String mensagem) {
        super(mensagem);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
