package com.grupo52.execution.handler;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String message, List<String> messages, String exceptionType) {

    public ErrorResponse(String message, String exceptionType) {
        this(message, null, exceptionType);
    }
}
