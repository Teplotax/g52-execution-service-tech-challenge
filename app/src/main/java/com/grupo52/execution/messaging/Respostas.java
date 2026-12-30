package com.grupo52.execution.messaging;

import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.gateway.MensagemGateway;
import com.grupo52.execution.observability.Rastreio;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

// respostas para o orquestrador, gravadas na outbox dentro da transação de quem chamou
@Component
@RequiredArgsConstructor
public class Respostas {

    public static final String DESTINO = "os";

    private final MensagemGateway mensagens;
    private final Clock clock;

    // correlationId é o da requisição que abriu a saga, mesmo quando a resposta sai de uma rota do mecânico
    public TransactWriteItem para(Execucao e, String tipo, Object payload) {
        String correlationId = e.getCorrelationId() != null ? e.getCorrelationId() : MDC.get("correlationId");
        return montar(tipo, e.getSagaId(), e.getOsId(), correlationId, payload);
    }

    // compensação para uma OS que nunca chegou aqui
    public TransactWriteItem para(Comando c, String tipo) {
        return montar(tipo, c.sagaId(), c.osId(), c.correlationId(), Map.of());
    }

    private TransactWriteItem montar(String tipo, String sagaId, Long osId, String correlationId, Object payload) {
        Rastreio.marcar(null, sagaId, osId);
        Envelope<Object> envelope = new Envelope<>(UUID.randomUUID(), tipo, sagaId, osId, correlationId,
                clock.instant(), Envelope.PRODUCER, payload);
        return mensagens.enviar(DESTINO, envelope);
    }
}
