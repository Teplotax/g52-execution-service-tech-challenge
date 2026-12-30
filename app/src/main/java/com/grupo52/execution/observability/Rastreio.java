package com.grupo52.execution.observability;

import com.newrelic.api.agent.ConcurrentHashMapHeaders;
import com.newrelic.api.agent.HeaderType;
import com.newrelic.api.agent.Headers;
import com.newrelic.api.agent.NewRelic;
import com.newrelic.api.agent.TransportType;
import org.slf4j.MDC;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

// ids nos logs e no new relic, e o trace que segue pelas filas; sem o agente o trace fica vazio
public final class Rastreio {

    public static final String TRACE = "newrelic";
    static final int MAX_TRACE = 1000;

    private Rastreio() {}

    // null não apaga o que já estava marcado
    public static void marcar(String correlationId, String sagaId, Long osId) {
        marcar("correlationId", correlationId);
        marcar("sagaId", sagaId);
        marcar("osId", osId == null ? null : osId.toString());
    }

    public static void limpar() {
        MDC.remove("correlationId");
        MDC.remove("sagaId");
        MDC.remove("osId");
    }

    // vai junto na outbox: o envio para o sqs acontece depois, fora da transação que gerou a mensagem
    public static String trace() {
        Headers headers = ConcurrentHashMapHeaders.build(HeaderType.MESSAGE);
        NewRelic.getAgent().getTransaction().insertDistributedTraceHeaders(headers);
        String trace = headers.getHeader(TRACE);
        return trace == null || trace.length() > MAX_TRACE ? null : trace;
    }

    // liga o consumo ao trace de quem mandou a mensagem
    public static void continuar(Message m) {
        NewRelic.setTransactionName("Mensagem", atributo(m, "type", "desconhecida"));
        String trace = atributo(m, TRACE, null);
        if (trace == null) return;
        Headers headers = ConcurrentHashMapHeaders.build(HeaderType.MESSAGE);
        headers.setHeader(TRACE, trace);
        NewRelic.getAgent().getTransaction().acceptDistributedTraceHeaders(TransportType.Queue, headers);
    }

    public static String atributo(Message m, String nome, String padrao) {
        MessageAttributeValue v = m.messageAttributes().get(nome);
        return v == null || v.stringValue() == null ? padrao : v.stringValue();
    }

    private static void marcar(String chave, String valor) {
        if (valor == null) return;
        MDC.put(chave, valor);
        NewRelic.addCustomParameter(chave, valor);
    }
}
