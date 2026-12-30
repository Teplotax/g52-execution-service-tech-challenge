package com.grupo52.execution.observability;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageAttributeValue;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class RastreioTest {

    @AfterEach
    void limpar() {
        Rastreio.limpar();
    }

    @Test
    void nuloNaoApagaOQueJaEstava() {
        Rastreio.marcar("c-1", null, null);
        Rastreio.marcar(null, "s-1", 7L);

        assertThat(MDC.get("correlationId")).isEqualTo("c-1");
        assertThat(MDC.get("sagaId")).isEqualTo("s-1");
        assertThat(MDC.get("osId")).isEqualTo("7");

        Rastreio.limpar();
        assertThat(MDC.get("correlationId")).isNull();
        assertThat(MDC.get("sagaId")).isNull();
        assertThat(MDC.get("osId")).isNull();
    }

    @Test
    void semAgenteNaoTemTraceENadaQuebra() {
        assertThat(Rastreio.trace()).isNull();
        MessageAttributeValue trace = MessageAttributeValue.builder().dataType("String").stringValue("abc").build();
        assertThatCode(() -> Rastreio.continuar(Message.builder()
                .messageAttributes(Map.of(Rastreio.TRACE, trace)).build())).doesNotThrowAnyException();
        assertThatCode(() -> Rastreio.continuar(Message.builder().build())).doesNotThrowAnyException();
    }
}
