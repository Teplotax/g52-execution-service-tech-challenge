package com.grupo52.execution.messaging;

// já processada antes: o consumidor só confirma
public class MensagemDuplicada extends RuntimeException {

    public MensagemDuplicada(String messageId) {
        super("mensagem já processada: " + messageId);
    }
}
