package com.grupo52.execution.controller;

import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.dto.request.ServicoRequest;
import com.grupo52.execution.usecase.CatalogoUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/servicos")
@RequiredArgsConstructor
public class ServicoController {

    private final CatalogoUseCase useCase;

    @GetMapping
    public List<Servico> listar() {
        return useCase.listarServicos();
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
