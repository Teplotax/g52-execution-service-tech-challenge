package com.grupo52.execution.messaging;

import com.grupo52.execution.gateway.MensagemGateway;
import com.grupo52.execution.gateway.MensagemGateway.Pendente;
import com.grupo52.execution.observability.Rastreio;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// lê as pendentes pelo gsi1, pega cada uma com uma condição (outra réplica não envia a mesma) e manda para o sqs
@Slf4j
@Component
@ConditionalOnProperty(name = "app.outbox.publicar", havingValue = "true")
public class OutboxPublisher {

    private static final Duration PRAZO_ENVIO = Duration.ofSeconds(60);

    private final MensagemGateway mensagens;
    private final SqsClient sqs;
    private final Filas filas;
    private final int lote;
    private final Map<String, String> urls = new ConcurrentHashMap<>();

    public OutboxPublisher(MensagemGateway mensagens, SqsClient sqs, Filas filas, @Value("${app.outbox.lote:10}") int lote) {
        this.mensagens = mensagens;
        this.sqs = sqs;
        this.filas = filas;
        this.lote = lote;
    }

    @Scheduled(fixedDelayString = "${app.outbox.intervalo-ms:1000}")
    public void publicar() {
        for (Pendente p : mensagens.pendentes(lote)) {
            if (!mensagens.pegar(p, PRAZO_ENVIO)) continue;
            try {
                enviar(p);
                mensagens.enviada(p);
            } catch (Exception e) {
                log.warn("falha ao publicar {} {} para {}: {}", p.tipo(), p.id(), p.destino(), e.getMessage());
                mensagens.falhou(p, e.getClass().getSimpleName() + ": " + e.getMessage());
            }
        }
    }

    private void enviar(Pendente p) {
        String fila = filas.destino(p.destino());
        if (fila == null || fila.isBlank()) throw new IllegalStateException("fila não configurada para o destino " + p.destino());
        String url = urls.computeIfAbsent(fila, f -> sqs.getQueueUrl(r -> r.queueName(f)).queueUrl());
        Map<String, MessageAttributeValue> atributos = new HashMap<>();
        atributos.put("type", texto(p.tipo()));
        if (p.correlationId() != null) atributos.put("correlationId", texto(p.correlationId()));
        if (p.sagaId() != null) atributos.put("sagaId", texto(p.sagaId()));
        if (p.trace() != null) atributos.put(Rastreio.TRACE, texto(p.trace()));
        sqs.sendMessage(r -> r.queueUrl(url).messageBody(p.corpo()).messageAttributes(atributos));
    }

    private static MessageAttributeValue texto(String valor) {
        return MessageAttributeValue.builder().dataType("String").stringValue(valor).build();
    }
}
