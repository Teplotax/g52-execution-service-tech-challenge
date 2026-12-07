package com.grupo52.execution.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;

import java.util.List;

// long polling na fila de comandos; só apaga a mensagem depois de processar (ou se for repetida)
@Slf4j
@Component
@ConditionalOnProperty(name = "app.filas.consumir", havingValue = "true")
public class ComandoListener implements SmartLifecycle {

    private final SqsClient sqs;
    private final Filas filas;
    private final Despachante despachante;
    private volatile boolean rodando;
    private Thread thread;
    private String url;

    public ComandoListener(SqsClient sqs, Filas filas, Despachante despachante) {
        this.sqs = sqs;
        this.filas = filas;
        this.despachante = despachante;
    }

    @Override
    public void start() {
        rodando = true;
        thread = Thread.ofVirtual().name("comandos").start(this::loop);
    }

    @Override
    public void stop() {
        rodando = false;
        if (thread != null) thread.interrupt();
    }

    @Override
    public boolean isRunning() {
        return rodando;
    }

    private void loop() {
        while (rodando) {
            try {
                receberUmaVez();
            } catch (Exception e) {
                if (!rodando) return;
                log.error("falha ao ler a fila de comandos", e);
                pausa();
            }
        }
    }

    void receberUmaVez() {
        if (url == null) url = sqs.getQueueUrl(r -> r.queueName(filas.entrada())).queueUrl();
        List<Message> mensagens = sqs.receiveMessage(r -> r.queueUrl(url).maxNumberOfMessages(10).waitTimeSeconds(10)).messages();
        for (Message m : mensagens) {
            if (tratar(m)) sqs.deleteMessage(r -> r.queueUrl(url).receiptHandle(m.receiptHandle()));
        }
    }

    // false deixa a mensagem voltar depois do visibility timeout; na quinta vez ela vai para a dlq
    boolean tratar(Message m) {
        try {
            despachante.processar(m.body());
            return true;
        } catch (MensagemDuplicada e) {
            log.info(e.getMessage());
            return true;
        } catch (Exception e) {
            log.error("falha ao processar a mensagem {}", m.messageId(), e);
            return false;
        }
    }

    private static void pausa() {
        try {
            Thread.sleep(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
