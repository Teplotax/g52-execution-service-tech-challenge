package com.grupo52.execution;

import com.amazonaws.services.dynamodbv2.local.embedded.DynamoDBEmbedded;
import com.grupo52.execution.gateway.Tabelas;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.util.ArrayList;
import java.util.List;

// dynamodb local em memória, um por jvm; as tabelas seguem o infra/dynamodb.tf
@TestConfiguration(proxyBeanMethods = false)
public class DynamoLocal {

    private static DynamoDbClient cliente;

    public static synchronized DynamoDbClient cliente(Tabelas tabelas) {
        if (cliente == null) {
            cliente = DynamoDBEmbedded.create().dynamoDbClient();
            criar(tabelas.catalogo(), true, true);
            criar(tabelas.execucoes(), true, false);
            criar(tabelas.mensagens(), false, false);
        }
        return cliente;
    }

    @Bean
    @Primary
    DynamoDbClient dynamoLocal(Tabelas tabelas) {
        return cliente(tabelas);
    }

    private static void criar(String nome, boolean comSk, boolean comGsi2) {
        List<AttributeDefinition> atributos = new ArrayList<>();
        List<KeySchemaElement> chave = new ArrayList<>();
        List<GlobalSecondaryIndex> indices = new ArrayList<>();
        atributos.add(texto("pk"));
        chave.add(KeySchemaElement.builder().attributeName("pk").keyType(KeyType.HASH).build());
        if (comSk) {
            atributos.add(texto("sk"));
            chave.add(KeySchemaElement.builder().attributeName("sk").keyType(KeyType.RANGE).build());
        }
        indices.add(gsi("gsi1", atributos));
        if (comGsi2) indices.add(gsi("gsi2", atributos));
        cliente.createTable(r -> r.tableName(nome).attributeDefinitions(atributos).keySchema(chave)
                .globalSecondaryIndexes(indices).billingMode(BillingMode.PAY_PER_REQUEST));
    }

    private static GlobalSecondaryIndex gsi(String nome, List<AttributeDefinition> atributos) {
        atributos.add(texto(nome + "pk"));
        atributos.add(texto(nome + "sk"));
        return GlobalSecondaryIndex.builder().indexName(nome)
                .keySchema(KeySchemaElement.builder().attributeName(nome + "pk").keyType(KeyType.HASH).build(),
                        KeySchemaElement.builder().attributeName(nome + "sk").keyType(KeyType.RANGE).build())
                .projection(Projection.builder().projectionType(ProjectionType.ALL).build())
                .build();
    }

    private static AttributeDefinition texto(String nome) {
        return AttributeDefinition.builder().attributeName(nome).attributeType(ScalarAttributeType.S).build();
    }
}
