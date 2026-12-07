package com.grupo52.execution.dto.response;

import com.grupo52.execution.domain.Produto;

public record EstoqueResponse(String sku, String nome, String tipo, Integer estoque, Integer reservado,
                              Integer disponivel, Integer estoqueMinimo, boolean abaixoDoMinimo) {

    public static EstoqueResponse of(Produto p) {
        return new EstoqueResponse(p.getSku(), p.getNome(), p.getTipo().name(), p.getEstoque(), p.getReservado(),
                p.disponivel(), p.getEstoqueMinimo(), p.abaixoDoMinimo());
    }
}
