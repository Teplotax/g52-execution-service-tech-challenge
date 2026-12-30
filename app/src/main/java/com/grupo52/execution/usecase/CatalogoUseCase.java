package com.grupo52.execution.usecase;

import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.domain.FiltroProduto;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.exception.NaoEncontradoException;
import com.grupo52.execution.exception.RegraException;
import com.grupo52.execution.gateway.CatalogoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class CatalogoUseCase {

    private final CatalogoGateway catalogo;

    public List<Servico> listarServicos(String nome) {
        return catalogo.listarServicos().stream().filter(s -> contem(s.nome(), nome)).toList();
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

    public List<Produto> listar(FiltroProduto f) {
        if (f.ano() != null && f.modeloId() == null) throw new RegraException("Informe o modeloId para filtrar por ano");
        Stream<Produto> produtos = catalogo.listarProdutos(f.tipo(), f.categoria()).stream()
                .filter(p -> contem(p.getNome(), f.nome()));
        if (f.modeloId() != null) {
            Set<String> servem = catalogo.aplicaveis(f.modeloId(), f.tipo(), f.categoria()).stream()
                    .filter(a -> f.ano() == null || a.aplicacao().atende(f.modeloId(), f.ano()))
                    .map(CatalogoGateway.Aplicavel::chaveProduto).collect(Collectors.toSet());
            produtos = produtos.filter(p -> servem.contains(p.chave()));
        }
        return produtos.toList();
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

    // "oleo" acha "Óleo"
    private static boolean contem(String texto, String busca) {
        return busca == null || simples(texto).contains(simples(busca.strip()));
    }

    private static String simples(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static String nome(TipoItem tipo) {
        return tipo == TipoItem.PECA ? "Peça" : "Insumo";
    }
}
