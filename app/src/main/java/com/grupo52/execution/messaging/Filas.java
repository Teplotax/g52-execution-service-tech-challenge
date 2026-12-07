package com.grupo52.execution.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

// nomes vêm do configmap gerado pelo terraform
@ConfigurationProperties("app.filas")
public record Filas(String entrada, String os) {

    public String destino(String destino) {
        return "os".equals(destino) ? os : null;
    }
}
