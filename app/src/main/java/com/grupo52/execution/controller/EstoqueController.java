package com.grupo52.execution.controller;

import com.grupo52.execution.dto.request.MovimentoEstoqueRequest;
import com.grupo52.execution.dto.response.EstoqueResponse;
import com.grupo52.execution.dto.response.PagedResponse;
import com.grupo52.execution.usecase.EstoqueUseCase;
import com.grupo52.execution.validation.Ean;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/estoque")
@RequiredArgsConstructor
public class EstoqueController {

    private final EstoqueUseCase useCase;

    @GetMapping
    public PagedResponse<EstoqueResponse> listar(
            @RequestParam(defaultValue = "false") boolean abaixoDoMinimo,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PagedResponse.of(useCase.listar(abaixoDoMinimo), page, size, EstoqueResponse::of);
    }

    @GetMapping("/ean/{ean}")
    public EstoqueResponse porEan(@PathVariable @Ean String ean) {
        return EstoqueResponse.of(useCase.buscarPorEan(ean));
    }

    @PostMapping("/entrada")
    public EstoqueResponse entrada(@Valid @RequestBody MovimentoEstoqueRequest request) {
        return EstoqueResponse.of(useCase.entrada(request.sku(), request.quantidade()));
    }

    @PostMapping("/saida")
    public EstoqueResponse saida(@Valid @RequestBody MovimentoEstoqueRequest request) {
        return EstoqueResponse.of(useCase.saida(request.sku(), request.quantidade()));
    }
}
