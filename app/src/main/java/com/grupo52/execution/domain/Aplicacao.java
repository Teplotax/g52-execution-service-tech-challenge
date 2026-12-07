package com.grupo52.execution.domain;

// em quais modelos e anos o item serve, e quanto vai por serviço
public record Aplicacao(Long modeloId, String modelo, Integer anoInicio, Integer anoFim, Integer quantidade) {

    public boolean atende(Long modeloId, Integer ano) {
        return this.modeloId.equals(modeloId) && ano >= anoInicio && ano <= anoFim;
    }
}
