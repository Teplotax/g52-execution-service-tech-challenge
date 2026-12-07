package com.grupo52.execution.domain;

import com.grupo52.execution.domain.enums.TipoItem;

import java.math.BigDecimal;

public record ItemDiagnosticado(String sku, String nome, TipoItem tipo, Integer quantidade, BigDecimal precoUnitario) {

    public BigDecimal total() {
        return precoUnitario.multiply(BigDecimal.valueOf(quantidade));
    }
}
