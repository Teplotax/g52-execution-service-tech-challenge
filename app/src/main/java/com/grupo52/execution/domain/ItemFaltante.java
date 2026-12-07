package com.grupo52.execution.domain;

// comprar é o que falta para cobrir a necessidade, olhando o disponível na hora da reserva
public record ItemFaltante(String sku, String nome, Integer necessario, Integer disponivel) {

    public int comprar() {
        return necessario - Math.max(disponivel, 0);
    }
}
