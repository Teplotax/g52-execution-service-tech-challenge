package com.grupo52.execution.gateway;

import com.grupo52.execution.messaging.Envelope;
import com.grupo52.execution.observability.Rastreio;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.grupo52.execution.gateway.Dynamo.*;

// tabela mensagens: MSG#<id> serve para a deduplicação do que chega e para a outbox do que sai;
// só as pendentes de envio ficam no gsi1
@Component
@RequiredArgsConstructor
public class MensagemGateway {

    private static final String PENDENTE = "PENDENTE";
    private static final Duration GUARDA = Duration.ofDays(7);
    private static final int MAX_ERRO = 1000;

    private final DynamoDbClient dynamo;
    private final Tabelas tabelas;
    private final ObjectMapper json;
    private final Clock clock;

    public record Pendente(String id, String destino, String tipo, String corpo, String correlationId,
                           String sagaId, String trace, int tentativas, String ordem) {}

    // falha com rótulo "dedup" se a mensagem já foi processada
    public TransactWriteItem recebida(String messageId, String tipo) {
        Instant agora = clock.instant();
        return TransactWriteItem.builder().put(p -> p.tableName(tabelas.mensagens())
                .item(new Item().s(PK, "MSG#" + messageId).s("direcao", "ENTRADA").s("tipo", tipo)
                        .s("recebidaEm", instante(agora)).n("expiraEm", agora.plus(GUARDA).getEpochSecond()).mapa())
                .conditionExpression("attribute_not_exists(pk)")).build();
    }

    public TransactWriteItem enviar(String destino, Envelope<?> envelope) {
        Instant agora = clock.instant();
        String id = envelope.messageId().toString();
        return TransactWriteItem.builder().put(p -> p.tableName(tabelas.mensagens())
                .item(new Item().s(PK, "MSG#" + id).s("direcao", "SAIDA").s("destino", destino)
                        .s("tipo", envelope.type()).s("correlationId", envelope.correlationId())
                        .s("sagaId", envelope.sagaId()).s("trace", Rastreio.trace())
                        .s("corpo", json.writeValueAsString(envelope)).s("criadoEm", instante(agora))
                        .n("tentativas", 0).s("gsi1pk", PENDENTE).s("gsi1sk", instante(agora) + "#" + id).mapa()))
                .build();
    }

    public List<Pendente> pendentes(int limite) {
        String agora = instante(clock.instant()) + "#~";
        return dynamo.query(r -> r.tableName(tabelas.mensagens()).indexName("gsi1")
                        .keyConditionExpression("gsi1pk = :p AND gsi1sk <= :agora")
                        .expressionAttributeValues(Map.of(":p", s(PENDENTE), ":agora", s(agora)))
                        .limit(limite))
                .items().stream()
                .map(i -> new Pendente(texto(i, PK).substring(4), texto(i, "destino"), texto(i, "tipo"), texto(i, "corpo"),
                        texto(i, "correlationId"), texto(i, "sagaId"), texto(i, "trace"), inteiro(i, "tentativas"), texto(i, "gsi1sk")))
                .toList();
    }

    // empurra a próxima tentativa para frente antes de enviar; se outra réplica pegou antes, a condição falha
    public boolean pegar(Pendente p, Duration prazo) {
        Instant quando = clock.instant().plus(prazo);
        try {
            dynamo.updateItem(r -> r.tableName(tabelas.mensagens()).key(chave("MSG#" + p.id()))
                    .updateExpression("SET gsi1sk = :nova")
                    .conditionExpression("gsi1sk = :lida")
                    .expressionAttributeValues(Map.of(":nova", s(instante(quando) + "#" + p.id()), ":lida", s(p.ordem()))));
            return true;
        } catch (ConditionalCheckFailedException e) {
            return false;
        }
    }

    public void enviada(Pendente p) {
        Instant agora = clock.instant();
        dynamo.updateItem(r -> r.tableName(tabelas.mensagens()).key(chave("MSG#" + p.id()))
                .updateExpression("SET enviadoEm = :agora, expiraEm = :expira REMOVE gsi1pk, gsi1sk, ultimoErro")
                .expressionAttributeValues(Map.of(":agora", s(instante(agora)),
                        ":expira", n(agora.plus(GUARDA).getEpochSecond()))));
    }

    // espera dobra a cada falha, até 5 minutos
    public void falhou(Pendente p, String erro) {
        int tentativas = p.tentativas() + 1;
        long espera = Math.min(1L << Math.min(tentativas, 20), 300);
        String texto = erro == null ? "" : erro.length() > MAX_ERRO ? erro.substring(0, MAX_ERRO) : erro;
        dynamo.updateItem(r -> r.tableName(tabelas.mensagens()).key(chave("MSG#" + p.id()))
                .updateExpression("SET tentativas = :t, ultimoErro = :e, gsi1sk = :proxima")
                .expressionAttributeValues(Map.of(":t", n(tentativas), ":e", s(texto),
                        ":proxima", s(instante(clock.instant().plusSeconds(espera)) + "#" + p.id()))));
    }
}
