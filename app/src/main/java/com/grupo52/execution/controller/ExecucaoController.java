package com.grupo52.execution.controller;

import com.grupo52.execution.domain.enums.StatusExecucao;
import com.grupo52.execution.dto.request.DiagnosticoRequest;
import com.grupo52.execution.dto.response.ExecucaoResponse;
import com.grupo52.execution.usecase.ExecucaoUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/execucoes")
@RequiredArgsConstructor
public class ExecucaoController {

    private final ExecucaoUseCase useCase;

    // sem filtro mostra a fila: na fila e em execução, na ordem de chegada
    @GetMapping
    public List<ExecucaoResponse> listar(@RequestParam(required = false) List<StatusExecucao> status) {
        List<StatusExecucao> filtro = status == null || status.isEmpty()
                ? List.of(StatusExecucao.NA_FILA, StatusExecucao.EM_EXECUCAO) : status;
        return useCase.listar(filtro).stream().map(ExecucaoResponse::of).toList();
    }

    @GetMapping("/{osId}")
    public ExecucaoResponse buscar(@PathVariable Long osId) {
        return ExecucaoResponse.of(useCase.buscar(osId));
    }

    @PostMapping("/{osId}/diagnostico")
    public ExecucaoResponse diagnosticar(@PathVariable Long osId, @Valid @RequestBody DiagnosticoRequest request) {
        return ExecucaoResponse.of(useCase.diagnosticar(osId, request.servicos(), request.observacoes()));
    }

    @PostMapping("/{osId}/iniciar")
    public ExecucaoResponse iniciar(@PathVariable Long osId) {
        return ExecucaoResponse.of(useCase.iniciar(osId));
    }

    @PostMapping("/{osId}/finalizar")
    public ExecucaoResponse finalizar(@PathVariable Long osId) {
        return ExecucaoResponse.of(useCase.finalizar(osId));
    }
}
