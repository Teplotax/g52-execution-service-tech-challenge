package com.grupo52.execution.dto.request;

import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoPeca;
import com.grupo52.execution.validation.SafeDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

@SafeDto
public record ServicoRequest(
        @NotBlank String nome,
        @NotNull @DecimalMin("0.0") BigDecimal horasTecnicas,
        @NotNull List<@Valid @NotNull PecaNecessaria> pecas,
        @NotNull List<@NotNull TipoInsumo> insumos) {

    public record PecaNecessaria(@NotNull TipoPeca tipoPeca, @NotNull @Min(1) Integer quantidade) {}

    public Servico toDomain(Long id) {
        return new Servico(id, nome, horasTecnicas,
                pecas.stream().map(p -> new Servico.PecaNecessaria(p.tipoPeca(), p.quantidade())).toList(),
                List.copyOf(insumos));
    }
}
