package com.grupo52.execution.dto.request;

import com.grupo52.execution.validation.SafeDto;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@SafeDto
public record MovimentoEstoqueRequest(@NotBlank String sku, @NotNull @Min(1) Integer quantidade) {}
