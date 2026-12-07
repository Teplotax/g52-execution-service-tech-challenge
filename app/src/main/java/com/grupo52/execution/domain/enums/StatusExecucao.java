package com.grupo52.execution.domain.enums;

import java.util.Set;

public enum StatusExecucao {
    EM_DIAGNOSTICO,
    DIAGNOSTICADA,
    AGUARDANDO_AQUISICAO,
    AQUISICAO_RECUSADA,
    RESERVADA,
    NA_FILA,
    EM_EXECUCAO,
    FINALIZADA,
    CANCELADA,
    ENCERRADA;

    // o que aparece na fila quando ninguém filtra
    public static final Set<StatusExecucao> FILA = Set.of(NA_FILA, EM_EXECUCAO);
}
