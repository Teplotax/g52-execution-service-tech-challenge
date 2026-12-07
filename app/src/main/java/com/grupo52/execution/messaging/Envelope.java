package com.grupo52.execution.messaging;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

// formato em docs/arquitetura/mensagens.md
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Envelope<T>(UUID messageId, String type, String sagaId, Long osId, String correlationId,
                          Instant occurredAt, String producer, T payload) {

    public static final String PRODUCER = "execution-service";
}
