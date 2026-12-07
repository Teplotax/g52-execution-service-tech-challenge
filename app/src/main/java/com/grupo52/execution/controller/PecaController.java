package com.grupo52.execution.controller;

import com.grupo52.execution.domain.enums.TipoPeca;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.dto.request.AplicacaoRequest;
import com.grupo52.execution.dto.request.AtualizarItemRequest;
import com.grupo52.execution.dto.request.PecaRequest;
import com.grupo52.execution.dto.response.ItemResponse;
import com.grupo52.execution.usecase.CatalogoUseCase;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/pecas")
public class PecaController extends ItemCatalogoController {

    public PecaController(CatalogoUseCase useCase) {
        super(useCase, TipoItem.PECA);
    }

    @GetMapping
    public List<ItemResponse> listar(@RequestParam(required = false) TipoPeca tipoPeca) {
        return listar(tipoPeca == null ? null : tipoPeca.name());
    }

    @GetMapping("/{sku}")
    public ItemResponse buscar(@PathVariable String sku) {
        return super.buscar(sku);
    }

    @PostMapping
    public ResponseEntity<ItemResponse> criar(@Valid @RequestBody PecaRequest request) {
        return criar(request.toDomain());
    }

    @PutMapping("/{sku}")
    public ItemResponse atualizar(@PathVariable String sku, @Valid @RequestBody AtualizarItemRequest request) {
        return super.atualizar(sku, request);
    }

    @DeleteMapping("/{sku}")
    public ResponseEntity<Void> remover(@PathVariable String sku) {
        return super.remover(sku);
    }

    @PostMapping("/{sku}/aplicacoes")
    public ItemResponse adicionarAplicacao(@PathVariable String sku, @Valid @RequestBody AplicacaoRequest request) {
        return super.adicionarAplicacao(sku, request);
    }

    @DeleteMapping("/{sku}/aplicacoes/{modeloId}/{anoInicio}")
    public ResponseEntity<Void> removerAplicacao(@PathVariable String sku, @PathVariable Long modeloId,
                                                 @PathVariable Integer anoInicio) {
        return super.removerAplicacao(sku, modeloId, anoInicio);
    }
}
