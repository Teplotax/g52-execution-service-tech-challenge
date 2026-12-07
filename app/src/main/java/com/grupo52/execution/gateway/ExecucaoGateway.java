package com.grupo52.execution.gateway;

import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.ItemFaltante;
import com.grupo52.execution.domain.ServicoDiagnosticado;
import com.grupo52.execution.domain.Veiculo;
import com.grupo52.execution.domain.enums.StatusExecucao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.grupo52.execution.gateway.Dynamo.*;

// tabela execucoes: DADOS com o diagnóstico e o andamento, RESERVA#<produto> com o que está separado no estoque
@Component
@RequiredArgsConstructor
public class ExecucaoGateway {

    private static final String RESERVA = "RESERVA#";

    private final DynamoDbClient dynamo;
    private final Tabelas tabelas;
    private final ObjectMapper json;

    public record Reserva(String chaveProduto, int quantidade) {}

    public Optional<Execucao> buscar(Long osId) {
        var item = dynamo.getItem(r -> r.tableName(tabelas.execucoes()).key(chave(pk(osId), DADOS))).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(execucao(item));
    }

    // por status, na ordem em que entraram nele
    public List<Execucao> listar(StatusExecucao status) {
        QueryRequest q = QueryRequest.builder().tableName(tabelas.execucoes()).indexName("gsi1")
                .keyConditionExpression("gsi1pk = :s")
                .expressionAttributeValues(Map.of(":s", s("STATUS#" + status))).build();
        List<Execucao> lista = new ArrayList<>();
        Map<String, AttributeValue> inicio = null;
        do {
            QueryResponse r = dynamo.query(inicio == null ? q : q.toBuilder().exclusiveStartKey(inicio).build());
            r.items().forEach(i -> lista.add(execucao(i)));
            inicio = r.hasLastEvaluatedKey() && !r.lastEvaluatedKey().isEmpty() ? r.lastEvaluatedKey() : null;
        } while (inicio != null);
        return lista;
    }

    public List<Reserva> reservas(Long osId) {
        return dynamo.query(r -> r.tableName(tabelas.execucoes())
                        .keyConditionExpression("pk = :p AND begins_with(sk, :r)")
                        .expressionAttributeValues(Map.of(":p", s(pk(osId)), ":r", s(RESERVA))))
                .items().stream()
                .map(i -> new Reserva(texto(i, "produto"), inteiro(i, "quantidade")))
                .toList();
    }

    // versao 0 é execução nova; nas outras a gravação só passa se ninguém salvou antes
    public TransactWriteItem salvar(Execucao e) {
        Map<String, AttributeValue> item = item(pk(e.getOsId()), DADOS)
                .n("osId", e.getOsId()).s("sagaId", e.getSagaId()).s("correlationId", e.getCorrelationId())
                .s("status", e.getStatus().name()).s("observacoes", e.getObservacoes()).s("motivo", e.getMotivo())
                .s("veiculo", json.writeValueAsString(e.getVeiculo()))
                .s("servicos", json.writeValueAsString(e.getServicos()))
                .s("aprovados", json.writeValueAsString(e.getAprovados()))
                .s("faltantes", json.writeValueAsString(e.getFaltantes()))
                .s("criadaEm", instante(e.getCriadaEm())).s("atualizadaEm", instante(e.getAtualizadaEm()))
                .n("versao", e.getVersao() + 1)
                .s("gsi1pk", "STATUS#" + e.getStatus())
                .s("gsi1sk", instante(e.getAtualizadaEm()) + "#" + e.getOsId())
                .mapa();
        return TransactWriteItem.builder().put(p -> {
            p.tableName(tabelas.execucoes()).item(item);
            if (e.getVersao() == 0) {
                p.conditionExpression("attribute_not_exists(pk)");
            } else {
                p.conditionExpression("versao = :v").expressionAttributeValues(Map.of(":v", n(e.getVersao())));
            }
        }).build();
    }

    public TransactWriteItem reservar(Long osId, String chaveProduto, int quantidade) {
        return TransactWriteItem.builder().put(p -> p.tableName(tabelas.execucoes())
                .item(item(pk(osId), RESERVA + chaveProduto).s("produto", chaveProduto).n("quantidade", quantidade).mapa())
                .conditionExpression("attribute_not_exists(pk)")).build();
    }

    public TransactWriteItem removerReserva(Long osId, String chaveProduto) {
        return TransactWriteItem.builder().delete(d -> d.tableName(tabelas.execucoes())
                .key(chave(pk(osId), RESERVA + chaveProduto))
                .conditionExpression("attribute_exists(pk)")).build();
    }

    private static String pk(Long osId) {
        return "OS#" + osId;
    }

    private Execucao execucao(Map<String, AttributeValue> i) {
        return Execucao.builder()
                .osId(longo(i, "osId")).sagaId(texto(i, "sagaId")).correlationId(texto(i, "correlationId"))
                .status(StatusExecucao.valueOf(texto(i, "status")))
                .observacoes(texto(i, "observacoes")).motivo(texto(i, "motivo"))
                .veiculo(json.readValue(texto(i, "veiculo"), Veiculo.class))
                .servicos(new ArrayList<>(json.readValue(texto(i, "servicos"), new TypeReference<List<ServicoDiagnosticado>>() {})))
                .aprovados(new ArrayList<>(json.readValue(texto(i, "aprovados"), new TypeReference<List<Long>>() {})))
                .faltantes(new ArrayList<>(json.readValue(texto(i, "faltantes"), new TypeReference<List<ItemFaltante>>() {})))
                .criadaEm(instante(texto(i, "criadaEm"))).atualizadaEm(instante(texto(i, "atualizadaEm")))
                .versao(longo(i, "versao"))
                .build();
    }
}
