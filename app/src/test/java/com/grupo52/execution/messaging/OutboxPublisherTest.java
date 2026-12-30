package com.grupo52.execution.messaging;

import com.grupo52.execution.gateway.MensagemGateway;
import com.grupo52.execution.gateway.MensagemGateway.Pendente;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlResponse;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;
import software.amazon.awssdk.services.sqs.model.SqsException;

import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class OutboxPublisherTest {

    private final MensagemGateway mensagens = mock(MensagemGateway.class);
    private final SqsClient sqs = mock(SqsClient.class);
    private final OutboxPublisher publisher = new OutboxPublisher(mensagens, sqs, new Filas("entrada", "g52-os-saga-replies-dev"), 10);

    private static Pendente pendente(String destino, String correlationId) {
        return new Pendente("id-" + destino, destino, "ItensReservados", "{}", correlationId, correlationId, correlationId, 0, "x");
    }

    @Test
    void enviaComAtributosEMarcaComoEnviada() {
        Pendente a = pendente("os", "c-1");
        Pendente b = pendente("os", null);
        when(mensagens.pendentes(10)).thenReturn(List.of(a, b));
        when(mensagens.pegar(any(), any())).thenReturn(true);
        when(sqs.getQueueUrl(any(Consumer.class))).thenReturn(GetQueueUrlResponse.builder().queueUrl("https://sqs/os").build());
        when(sqs.sendMessage(any(Consumer.class))).thenAnswer(inv -> {
            SendMessageRequest.Builder req = SendMessageRequest.builder();
            ((Consumer<SendMessageRequest.Builder>) inv.getArgument(0)).accept(req);
            assertThat(req.build().queueUrl()).isEqualTo("https://sqs/os");
            assertThat(req.build().messageAttributes()).containsKey("type");
            return SendMessageResponse.builder().build();
        });

        publisher.publicar();

        verify(mensagens).enviada(a);
        verify(mensagens).enviada(b);
        verify(sqs, times(1)).getQueueUrl(any(Consumer.class));
    }

    @Test
    void outraReplicaPegouAntes() {
        when(mensagens.pendentes(10)).thenReturn(List.of(pendente("os", null)));
        when(mensagens.pegar(any(), any())).thenReturn(false);
        publisher.publicar();
        verifyNoInteractions(sqs);
        verify(mensagens, never()).enviada(any());
    }

    @Test
    void falhaReagenda() {
        Pendente semFila = pendente("billing", null);
        Pendente comErro = pendente("os", null);
        when(mensagens.pendentes(10)).thenReturn(List.of(semFila, comErro));
        when(mensagens.pegar(any(), any())).thenReturn(true);
        when(sqs.getQueueUrl(any(Consumer.class))).thenThrow(SqsException.builder().message("fora").build());

        publisher.publicar();

        verify(mensagens).falhou(eq(semFila), contains("fila não configurada"));
        verify(mensagens).falhou(eq(comErro), startsWith("SqsException"));
        verify(mensagens, never()).enviada(any());
        assertThat(new Filas("e", "o").destino("os")).isEqualTo("o");
    }
}
