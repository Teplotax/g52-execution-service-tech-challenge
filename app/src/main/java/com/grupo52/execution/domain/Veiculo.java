package com.grupo52.execution.domain;

// cópia que chega no IniciarDiagnostico; o dono é o OS Service
public record Veiculo(String placa, Long modeloId, String modelo, Integer ano) {}
