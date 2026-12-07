package com.grupo52.execution.messaging;

import tools.jackson.databind.JsonNode;

// envelope de um comando recebido do orquestrador
public record Comando(String messageId, String type, String sagaId, Long osId, String correlationId, JsonNode payload) {

    public String texto(String campo) {
        JsonNode v = payload == null ? null : payload.get(campo);
        return v == null || v.isNull() ? null : v.asString();
    }
}
