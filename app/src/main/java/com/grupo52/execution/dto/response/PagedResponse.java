package com.grupo52.execution.dto.response;

import java.util.List;
import java.util.function.Function;

// mesmo formato do os service; o catálogo é pequeno, então a página sai da lista já filtrada
public record PagedResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <D, T> PagedResponse<T> of(List<D> itens, int page, int size, Function<D, T> mapper) {
        List<T> content = itens.stream().skip((long) page * size).limit(size).map(mapper).toList();
        return new PagedResponse<>(content, page, size, itens.size(), Math.ceilDiv(itens.size(), size));
    }
}
