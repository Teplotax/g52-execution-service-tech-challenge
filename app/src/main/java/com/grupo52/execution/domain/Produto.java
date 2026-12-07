package com.grupo52.execution.domain;

import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.domain.enums.UnidadeDeMedida;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

// peça ou insumo; categoria é o TipoPeca ou o TipoInsumo
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
@NoArgsConstructor
public class Produto {

    private TipoItem tipo;
    private String categoria;
    private String sku;
    private String ean;
    private String nome;
    private BigDecimal preco;
    private int estoque;
    private int reservado;
    private int estoqueMinimo;
    private BigDecimal quantidadeEmbalagem;
    private UnidadeDeMedida unidadeDeMedida;

    @Builder.Default
    private List<Aplicacao> aplicacoes = new ArrayList<>();

    // também é o pk no dynamo
    public String chave() {
        return chave(tipo, sku);
    }

    public static String chave(TipoItem tipo, String sku) {
        return tipo + "#" + sku;
    }

    public int disponivel() {
        return estoque - reservado;
    }

    public boolean abaixoDoMinimo() {
        return disponivel() < estoqueMinimo;
    }
}
