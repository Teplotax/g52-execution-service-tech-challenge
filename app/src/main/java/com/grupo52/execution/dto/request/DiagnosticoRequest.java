package com.grupo52.execution.dto.request;

import com.grupo52.execution.validation.SafeDto;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@SafeDto
public record DiagnosticoRequest(@NotEmpty List<@NotNull Long> servicos, @Size(max = 2000) String observacoes) {}
