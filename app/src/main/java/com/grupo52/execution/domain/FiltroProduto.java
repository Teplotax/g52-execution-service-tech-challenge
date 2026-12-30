package com.grupo52.execution.domain;

import com.grupo52.execution.domain.enums.TipoItem;

// tudo opcional menos o tipo; o ano só vale junto com o modelo
public record FiltroProduto(TipoItem tipo, String categoria, String nome, Long modeloId, Integer ano) {}
