package com.grupo52.execution.controller;

import com.grupo52.execution.dto.request.MovimentoEstoqueRequest;
import com.grupo52.execution.dto.response.EstoqueResponse;
import com.grupo52.execution.usecase.EstoqueUseCase;
import com.grupo52.execution.validation.Ean;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/estoque")
@RequiredArgsConstructor
public class EstoqueController {

    private final EstoqueUseCase useCase;

    @GetMapping
    public List<EstoqueResponse> listar(@RequestParam(defaultValue = "false") boolean abaixoDoMinimo) {
        return useCase.listar(abaixoDoMinimo).stream().map(EstoqueResponse::of).toList();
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
