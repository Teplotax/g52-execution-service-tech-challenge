package com.grupo52.execution.controller;

import com.grupo52.execution.domain.FiltroProduto;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.dto.request.AplicacaoRequest;
import com.grupo52.execution.dto.request.AtualizarItemRequest;
import com.grupo52.execution.dto.response.ItemResponse;
import com.grupo52.execution.dto.response.PagedResponse;
import com.grupo52.execution.usecase.CatalogoUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;


// o que é igual em /pecas e /insumos; muda só o tipo
// quem recebe @Valid não pode ser sobrescrito, por isso atualizarItem e incluirAplicacao
abstract class ItemCatalogoController {

    protected final CatalogoUseCase useCase;
    private final TipoItem tipo;

    protected ItemCatalogoController(CatalogoUseCase useCase, TipoItem tipo) {
        this.useCase = useCase;
        this.tipo = tipo;
    }

    protected PagedResponse<ItemResponse> listar(Enum<?> categoria, String nome, Long modeloId, Integer ano, int page, int size) {
        var filtro = new FiltroProduto(tipo, categoria == null ? null : categoria.name(), nome, modeloId, ano);
        return PagedResponse.of(useCase.listar(filtro), page, size, ItemResponse::resumo);
    }

    protected ItemResponse buscar(String sku) {
        return ItemResponse.detalhe(useCase.buscar(tipo, sku));
    }

    protected ResponseEntity<ItemResponse> criar(Produto produto) {
        Produto criado = useCase.criar(produto);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{sku}").buildAndExpand(criado.getSku()).toUri();
        return ResponseEntity.created(location).body(ItemResponse.detalhe(criado));
    }

    protected ItemResponse atualizarItem(String sku, AtualizarItemRequest request) {
        return ItemResponse.detalhe(useCase.atualizar(request.toDomain(tipo, sku)));
    }

    protected ResponseEntity<Void> remover(String sku) {
        useCase.remover(tipo, sku);
        return ResponseEntity.noContent().build();
    }

    protected ItemResponse incluirAplicacao(String sku, AplicacaoRequest request) {
        return ItemResponse.detalhe(useCase.adicionarAplicacao(tipo, sku, request.toDomain()));
    }

    protected ResponseEntity<Void> removerAplicacao(String sku, Long modeloId, Integer anoInicio) {
        useCase.removerAplicacao(tipo, sku, modeloId, anoInicio);
        return ResponseEntity.noContent().build();
    }
}
