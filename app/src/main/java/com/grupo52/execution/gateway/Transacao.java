package com.grupo52.execution.gateway;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

import java.util.ArrayList;
import java.util.List;

// junta as escritas de uma operação numa TransactWriteItems; cada item tem um rótulo
// para saber qual condição falhou
public class Transacao {

    private final List<TransactWriteItem> itens = new ArrayList<>();
    private final List<String> rotulos = new ArrayList<>();

    public Transacao add(String rotulo, TransactWriteItem item) {
        itens.add(item);
        rotulos.add(rotulo);
        return this;
    }

    public boolean vazia() {
        return itens.isEmpty();
    }

    public void executar(DynamoDbClient dynamo) {
        if (itens.isEmpty()) return;
        try {
            dynamo.transactWriteItems(r -> r.transactItems(itens));
        } catch (TransactionCanceledException e) {
            List<String> falhas = new ArrayList<>();
            List<CancellationReason> motivos = e.cancellationReasons();
            for (int i = 0; i < motivos.size() && i < rotulos.size(); i++) {
                if ("ConditionalCheckFailed".equals(motivos.get(i).code())) falhas.add(rotulos.get(i));
            }
            if (falhas.isEmpty()) throw e;
            throw new FalhaDeCondicao(falhas);
        }
    }

    public static class FalhaDeCondicao extends RuntimeException {
        private final List<String> rotulos;

        public FalhaDeCondicao(List<String> rotulos) {
            super("condição falhou em " + rotulos);
            this.rotulos = rotulos;
        }

        public boolean falhou(String prefixo) {
            return rotulos.stream().anyMatch(r -> r.startsWith(prefixo));
        }
    }
}
