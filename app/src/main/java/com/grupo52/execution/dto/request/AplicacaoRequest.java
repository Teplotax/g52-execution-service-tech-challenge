package com.grupo52.execution.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.validation.SafeDto;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

// modeloId e nome vêm da listagem de modelos do OS Service
@SafeDto
public record AplicacaoRequest(
        @NotNull Long modeloId,
        @NotBlank String modelo,
        @NotNull @Min(1900) @Max(2100) Integer anoInicio,
        @NotNull @Min(1900) @Max(2100) Integer anoFim,
        @NotNull @Min(1) Integer quantidade) {

    @JsonIgnore
    @AssertTrue(message = "anoFim deve ser maior ou igual a anoInicio")
    public boolean isPeriodoValido() {
        return anoInicio == null || anoFim == null || anoFim >= anoInicio;
    }

    public Aplicacao toDomain() {
        return new Aplicacao(modeloId, modelo, anoInicio, anoFim, quantidade);
    }
}
