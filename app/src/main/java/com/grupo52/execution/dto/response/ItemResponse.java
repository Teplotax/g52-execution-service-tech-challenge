package com.grupo52.execution.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.enums.TipoItem;

import java.math.BigDecimal;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ItemResponse(String sku, String ean, String nome, String tipoPeca, String tipoInsumo, BigDecimal preco,
                           Integer estoque, Integer reservado, Integer disponivel, Integer estoqueMinimo,
                           BigDecimal quantidadeEmbalagem, String unidadeDeMedida, List<Aplicacao> aplicacoes) {

    public static ItemResponse resumo(Produto p) {
        return of(p, null);
    }

    public static ItemResponse detalhe(Produto p) {
        return of(p, p.getAplicacoes());
    }

    private static ItemResponse of(Produto p, List<Aplicacao> aplicacoes) {
        boolean peca = p.getTipo() == TipoItem.PECA;
        return new ItemResponse(p.getSku(), p.getEan(), p.getNome(), peca ? p.getCategoria() : null,
                peca ? null : p.getCategoria(), p.getPreco(), p.getEstoque(), p.getReservado(), p.disponivel(),
                p.getEstoqueMinimo(), p.getQuantidadeEmbalagem(),
                p.getUnidadeDeMedida() == null ? null : p.getUnidadeDeMedida().name(), aplicacoes);
    }
}
