package com.grupo52.execution.dto.request;

import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.domain.enums.UnidadeDeMedida;
import com.grupo52.execution.validation.Ean;
import com.grupo52.execution.validation.SafeDto;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

// estoque muda só por /estoque; embalagem e unidade valem só para insumo
@SafeDto
public record AtualizarItemRequest(
        @NotBlank @Ean String ean,
        @NotBlank String nome,
        @NotNull @DecimalMin("0.0") BigDecimal preco,
        @NotNull @Min(0) Integer estoqueMinimo,
        @DecimalMin(value = "0.0", inclusive = false) BigDecimal quantidadeEmbalagem,
        UnidadeDeMedida unidadeDeMedida) {

    public Produto toDomain(TipoItem tipo, String sku) {
        return Produto.builder().tipo(tipo).sku(sku).ean(ean).nome(nome).preco(preco).estoqueMinimo(estoqueMinimo)
                .quantidadeEmbalagem(tipo == TipoItem.INSUMO ? quantidadeEmbalagem : null)
                .unidadeDeMedida(tipo == TipoItem.INSUMO ? unidadeDeMedida : null)
                .build();
    }
}
