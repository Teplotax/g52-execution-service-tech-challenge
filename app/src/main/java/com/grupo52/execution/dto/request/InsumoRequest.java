package com.grupo52.execution.dto.request;

import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.domain.enums.UnidadeDeMedida;
import com.grupo52.execution.validation.Ean;
import com.grupo52.execution.validation.SafeDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@SafeDto
public record InsumoRequest(
        @NotBlank @Pattern(regexp = "[A-Z0-9_-]{3,50}", message = "deve ter de 3 a 50 letras maiúsculas, números, _ ou -") String sku,
        @NotBlank @Ean String ean,
        @NotBlank String nome,
        @NotNull TipoInsumo tipoInsumo,
        @NotNull @DecimalMin("0.0") BigDecimal preco,
        @NotNull @Min(0) Integer estoque,
        @NotNull @Min(0) Integer estoqueMinimo,
        @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal quantidadeEmbalagem,
        @NotNull UnidadeDeMedida unidadeDeMedida,
        List<@Valid @NotNull AplicacaoRequest> aplicacoes) {

    public Produto toDomain() {
        return Produto.builder().tipo(TipoItem.INSUMO).categoria(tipoInsumo.name()).sku(sku).ean(ean).nome(nome)
                .preco(preco).estoque(estoque).estoqueMinimo(estoqueMinimo)
                .quantidadeEmbalagem(quantidadeEmbalagem).unidadeDeMedida(unidadeDeMedida)
                .aplicacoes(new ArrayList<>(aplicacoes == null ? List.of() : aplicacoes.stream().map(AplicacaoRequest::toDomain).toList()))
                .build();
    }
}
