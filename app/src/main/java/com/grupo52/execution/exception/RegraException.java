package com.grupo52.execution.exception;

// pedido válido no formato mas impossível de atender (ex.: sem peça cadastrada para o modelo)
public class RegraException extends RuntimeException {

    public RegraException(String message) {
        super(message);
    }
}
