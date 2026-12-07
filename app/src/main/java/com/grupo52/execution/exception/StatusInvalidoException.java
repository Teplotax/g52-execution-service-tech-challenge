package com.grupo52.execution.exception;

// ação fora da ordem do fluxo
public class StatusInvalidoException extends RegraException {

    public StatusInvalidoException(String message) {
        super(message);
    }
}
