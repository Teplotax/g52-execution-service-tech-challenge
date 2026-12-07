package com.grupo52.execution.domain;

import java.math.BigDecimal;
import java.util.List;

public record ServicoDiagnosticado(Long servicoId, String nome, BigDecimal horasTecnicas, BigDecimal precoHoras,
                                   List<ItemDiagnosticado> itens) {

    public BigDecimal total() {
        return itens.stream().map(ItemDiagnosticado::total).reduce(precoHoras, BigDecimal::add);
    }
}
