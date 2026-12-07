package com.grupo52.execution.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AppConfigTest {

    @Test
    void criaBeans() {
        AppConfig config = new AppConfig();
        assertThat(config.clock()).isNotNull();
        try (var sqs = config.sqsClient("us-east-1");
             var dynamo = config.dynamoDbClient("us-east-1", "http://localhost:8000");
             var semEndpoint = config.dynamoDbClient("us-east-1", "")) {
            assertThat(sqs.serviceClientConfiguration().region().id()).isEqualTo("us-east-1");
            assertThat(dynamo.serviceClientConfiguration().endpointOverride()).isPresent();
            assertThat(semEndpoint.serviceClientConfiguration().endpointOverride()).isEmpty();
        }
    }
}
