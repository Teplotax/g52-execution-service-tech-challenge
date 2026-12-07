package com.grupo52.execution.usecase;

import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.exception.NaoEncontradoException;
import com.grupo52.execution.gateway.CatalogoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class EstoqueUseCase {

    private final CatalogoGateway catalogo;

    public List<Produto> listar(boolean soAbaixoDoMinimo) {
        return Stream.concat(catalogo.listarProdutos(TipoItem.PECA, null).stream(),
                        catalogo.listarProdutos(TipoItem.INSUMO, null).stream())
                .filter(p -> !soAbaixoDoMinimo || p.abaixoDoMinimo())
                .sorted(Comparator.comparing(Produto::getSku))
                .toList();
    }

    public Produto buscarPorEan(String ean) {
        return catalogo.buscarPorEan(ean).orElseThrow(() -> new NaoEncontradoException("Item não encontrado"));
    }

    public Produto entrada(String sku, int quantidade) {
        return catalogo.entrada(porSku(sku), quantidade);
    }

    // só sai o que não está reservado
    public Produto saida(String sku, int quantidade) {
        return catalogo.saida(porSku(sku), quantidade);
    }

    private Produto porSku(String sku) {
        return catalogo.buscarPorSku(sku).orElseThrow(() -> new NaoEncontradoException("Item não encontrado"));
    }
}
