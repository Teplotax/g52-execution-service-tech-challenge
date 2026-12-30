package com.grupo52.execution.controller;

import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.dto.request.ServicoRequest;
import com.grupo52.execution.dto.response.PagedResponse;
import com.grupo52.execution.usecase.CatalogoUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;


@RestController
@RequestMapping("/servicos")
@RequiredArgsConstructor
public class ServicoController {

    private final CatalogoUseCase useCase;

    @GetMapping
    public PagedResponse<Servico> listar(
            @RequestParam(required = false) String nome,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PagedResponse.of(useCase.listarServicos(nome), page, size, s -> s);
    }

    @GetMapping("/{id}")
    public Servico buscar(@PathVariable Long id) {
        return useCase.buscarServico(id);
    }

    @PostMapping
    public ResponseEntity<Servico> criar(@Valid @RequestBody ServicoRequest request) {
        Servico servico = useCase.criarServico(request.toDomain(null));
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(servico.id()).toUri();
        return ResponseEntity.created(location).body(servico);
    }

    @PutMapping("/{id}")
    public Servico atualizar(@PathVariable Long id, @Valid @RequestBody ServicoRequest request) {
        return useCase.atualizarServico(request.toDomain(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remover(@PathVariable Long id) {
        useCase.removerServico(id);
        return ResponseEntity.noContent().build();
    }
}
