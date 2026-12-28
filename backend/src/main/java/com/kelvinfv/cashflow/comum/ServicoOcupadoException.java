package com.kelvinfv.cashflow.comum;

/** O servidor está no limite, e o pedido pode dar certo se for repetido. Vira 503. */
public class ServicoOcupadoException extends RuntimeException {

    public ServicoOcupadoException(String mensagem) {
        super(mensagem);
    }
}
