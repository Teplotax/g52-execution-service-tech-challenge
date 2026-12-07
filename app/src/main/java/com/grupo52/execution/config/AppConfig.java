package com.grupo52.execution.config;

import com.grupo52.execution.gateway.Tabelas;
import com.grupo52.execution.messaging.Filas;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClientBuilder;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.net.URI;
import java.time.Clock;

@Configuration
@EnableScheduling
@EnableConfigurationProperties({Tabelas.class, Filas.class})
public class AppConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    // credenciais pela cadeia padrão: no cluster vem do irsa; endpoint só para rodar com dynamodb local
    @Bean(destroyMethod = "close")
    public DynamoDbClient dynamoDbClient(@Value("${app.aws.region}") String region,
                                         @Value("${app.dynamodb.endpoint:}") String endpoint) {
        DynamoDbClientBuilder builder = DynamoDbClient.builder().region(Region.of(region));
        if (!endpoint.isBlank()) builder.endpointOverride(URI.create(endpoint));
        return builder.build();
    }

    @Bean(destroyMethod = "close")
    @ConditionalOnExpression("${app.filas.consumir:false} or ${app.outbox.publicar:false}")
    public SqsClient sqsClient(@Value("${app.aws.region}") String region) {
        return SqsClient.builder().region(Region.of(region)).build();
    }
}
