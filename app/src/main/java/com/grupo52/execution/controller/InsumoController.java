package com.grupo52.execution.controller;

import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.dto.request.AplicacaoRequest;
import com.grupo52.execution.dto.request.AtualizarItemRequest;
import com.grupo52.execution.dto.request.InsumoRequest;
import com.grupo52.execution.dto.response.ItemResponse;
import com.grupo52.execution.dto.response.PagedResponse;
import com.grupo52.execution.usecase.CatalogoUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/insumos")
public class InsumoController extends ItemCatalogoController {

    public InsumoController(CatalogoUseCase useCase) {
        super(useCase, TipoItem.INSUMO);
    }

    @GetMapping
    public PagedResponse<ItemResponse> listar(
            @RequestParam(required = false) TipoInsumo tipoInsumo, @RequestParam(required = false) String nome,
            @RequestParam(required = false) Long modeloId, @RequestParam(required = false) Integer ano,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return super.listar(tipoInsumo, nome, modeloId, ano, page, size);
    }

    @GetMapping("/{sku}")
    public ItemResponse buscar(@PathVariable String sku) {
        return super.buscar(sku);
    }

    @PostMapping
    public ResponseEntity<ItemResponse> criar(@Valid @RequestBody InsumoRequest request) {
        return criar(request.toDomain());
    }

    @PutMapping("/{sku}")
    public ItemResponse atualizar(@PathVariable String sku, @Valid @RequestBody AtualizarItemRequest request) {
        return atualizarItem(sku, request);
    }

    @DeleteMapping("/{sku}")
    public ResponseEntity<Void> remover(@PathVariable String sku) {
        return super.remover(sku);
    }

    @PostMapping("/{sku}/aplicacoes")
    public ItemResponse adicionarAplicacao(@PathVariable String sku, @Valid @RequestBody AplicacaoRequest request) {
        return incluirAplicacao(sku, request);
    }

    @DeleteMapping("/{sku}/aplicacoes/{modeloId}/{anoInicio}")
    public ResponseEntity<Void> removerAplicacao(@PathVariable String sku, @PathVariable Long modeloId,
                                                 @PathVariable Integer anoInicio) {
        return super.removerAplicacao(sku, modeloId, anoInicio);
    }
}
