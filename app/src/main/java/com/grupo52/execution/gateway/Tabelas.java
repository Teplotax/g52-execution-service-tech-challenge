package com.grupo52.execution.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.dynamodb.tabelas")
public record Tabelas(String catalogo, String execucoes, String mensagens) {}
