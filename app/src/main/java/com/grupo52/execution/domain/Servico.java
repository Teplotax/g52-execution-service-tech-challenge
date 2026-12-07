package com.grupo52.execution.domain;

import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoPeca;

import java.math.BigDecimal;
import java.util.List;

// o serviço diz o tipo de peça; a peça exata sai do modelo e ano do veículo no diagnóstico
public record Servico(Long id, String nome, BigDecimal horasTecnicas, List<PecaNecessaria> pecas, List<TipoInsumo> insumos) {

    public record PecaNecessaria(TipoPeca tipoPeca, Integer quantidade) {}

    public Servico comId(Long novoId) {
        return new Servico(novoId, nome, horasTecnicas, pecas, insumos);
    }
}
