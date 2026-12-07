package com.grupo52.execution.messaging;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class ComandoListenerTest {

    private final SqsClient sqs = mock(SqsClient.class);
    private final Despachante despachante = mock(Despachante.class);
    private final ComandoListener listener = new ComandoListener(sqs, new Filas("comandos", "os"), despachante);

    private static Message msg(String corpo) {
        return Message.builder().messageId(corpo).body(corpo).receiptHandle("rh-" + corpo).build();
    }

    @Test
    void apagaSoOQueFoiProcessadoOuRepetido() {
        when(sqs.getQueueUrl(any(Consumer.class))).thenReturn(GetQueueUrlResponse.builder().queueUrl("https://sqs/c").build());
        when(sqs.receiveMessage(any(Consumer.class))).thenReturn(ReceiveMessageResponse.builder()
                .messages(msg("ok"), msg("repetida"), msg("erro")).build());
        doThrow(new MensagemDuplicada("repetida")).when(despachante).processar("repetida");
        doThrow(new IllegalStateException("x")).when(despachante).processar("erro");

        listener.receberUmaVez();
        listener.receberUmaVez();

        verify(sqs, times(1)).getQueueUrl(any(Consumer.class));
        verify(sqs, times(4)).deleteMessage(any(Consumer.class));
    }

    @Test
    void ciclo() throws Exception {
        when(sqs.getQueueUrl(any(Consumer.class))).thenThrow(new IllegalStateException("sem fila"));
        listener.start();
        assertThat(listener.isRunning()).isTrue();
        Thread.sleep(100);
        listener.stop();
        assertThat(listener.isRunning()).isFalse();
        new ComandoListener(sqs, new Filas("c", "o"), despachante).stop();
    }
}
