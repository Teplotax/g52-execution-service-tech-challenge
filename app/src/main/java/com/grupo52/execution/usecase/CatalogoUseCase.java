package com.grupo52.execution.usecase;

import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.exception.NaoEncontradoException;
import com.grupo52.execution.gateway.CatalogoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CatalogoUseCase {

    private final CatalogoGateway catalogo;

    public List<Servico> listarServicos() {
        return catalogo.listarServicos();
    }

    public Servico buscarServico(Long id) {
        return catalogo.buscarServico(id).orElseThrow(() -> new NaoEncontradoException("Serviço não encontrado"));
    }

    public Servico criarServico(Servico servico) {
        return catalogo.criarServico(servico);
    }

    public Servico atualizarServico(Servico servico) {
        return catalogo.atualizarServico(servico);
    }

    public void removerServico(Long id) {
        catalogo.removerServico(id);
    }

    public List<Produto> listar(TipoItem tipo, String categoria) {
        return catalogo.listarProdutos(tipo, categoria);
    }

    public Produto buscar(TipoItem tipo, String sku) {
        return catalogo.buscarProduto(tipo, sku).orElseThrow(() -> new NaoEncontradoException(nome(tipo) + " não encontrado"));
    }

    public Produto criar(Produto produto) {
        catalogo.criarProduto(produto);
        return buscar(produto.getTipo(), produto.getSku());
    }

    // tipo, categoria, sku e estoque não mudam aqui
    public Produto atualizar(Produto novo) {
        Produto atual = buscar(novo.getTipo(), novo.getSku());
        catalogo.atualizarProduto(atual, novo.toBuilder().categoria(atual.getCategoria()).build());
        return buscar(novo.getTipo(), novo.getSku());
    }

    public void remover(TipoItem tipo, String sku) {
        catalogo.removerProduto(buscar(tipo, sku));
    }

    public Produto adicionarAplicacao(TipoItem tipo, String sku, Aplicacao aplicacao) {
        catalogo.adicionarAplicacao(buscar(tipo, sku), aplicacao);
        return buscar(tipo, sku);
    }

    public void removerAplicacao(TipoItem tipo, String sku, Long modeloId, Integer anoInicio) {
        catalogo.removerAplicacao(buscar(tipo, sku), modeloId, anoInicio);
    }

    private static String nome(TipoItem tipo) {
        return tipo == TipoItem.PECA ? "Peça" : "Insumo";
    }
}
