package com.grupo52.execution.gateway;

import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.domain.enums.TipoPeca;
import com.grupo52.execution.domain.enums.UnidadeDeMedida;
import com.grupo52.execution.exception.ConflitoException;
import com.grupo52.execution.exception.NaoEncontradoException;
import com.grupo52.execution.exception.RegraException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.grupo52.execution.gateway.Dynamo.*;

// tabela catalogo: serviços, peças, insumos, aplicações e estoque
@Component
@RequiredArgsConstructor
public class CatalogoGateway {

    private static final String SERVICO = "SERVICO";
    private static final String APLICACAO = "APLICACAO#";
    private static final String CONTADOR = "CONTADOR#SERVICO";
    private static final String EAN = "EAN#";
    private static final String SEED = "CONFIG#SEED";

    private final DynamoDbClient dynamo;
    private final Tabelas tabelas;

    // serviços

    public List<Servico> listarServicos() {
        return consultar(QueryRequest.builder().tableName(tabelas.catalogo()).indexName("gsi1")
                .keyConditionExpression("gsi1pk = :p")
                .expressionAttributeValues(Map.of(":p", s(SERVICO))).build())
                .stream().map(CatalogoGateway::servico).toList();
    }

    public Optional<Servico> buscarServico(Long id) {
        return obter(SERVICO + "#" + id).map(CatalogoGateway::servico);
    }

    public Servico criarServico(Servico servico) {
        String valor = dynamo.updateItem(r -> r.tableName(tabelas.catalogo()).key(chave(CONTADOR, DADOS))
                        .updateExpression("ADD valor :um")
                        .expressionAttributeValues(Map.of(":um", n(1)))
                        .returnValues(ReturnValue.UPDATED_NEW))
                .attributes().get("valor").n();
        Servico novo = servico.comId(Long.parseLong(valor));
        dynamo.putItem(r -> r.tableName(tabelas.catalogo()).item(itemServico(novo)));
        return novo;
    }

    public Servico atualizarServico(Servico servico) {
        try {
            dynamo.putItem(r -> r.tableName(tabelas.catalogo()).item(itemServico(servico))
                    .conditionExpression("attribute_exists(pk)"));
            return servico;
        } catch (ConditionalCheckFailedException e) {
            throw new NaoEncontradoException("Serviço não encontrado");
        }
    }

    public void removerServico(Long id) {
        try {
            dynamo.deleteItem(r -> r.tableName(tabelas.catalogo()).key(chave(SERVICO + "#" + id, DADOS))
                    .conditionExpression("attribute_exists(pk)"));
        } catch (ConditionalCheckFailedException e) {
            throw new NaoEncontradoException("Serviço não encontrado");
        }
    }

    // seed: não sobrescreve o que já existe e deixa o contador à frente dos ids do seed
    public boolean semearServico(Servico servico) {
        boolean criado = putSeNaoExiste(itemServico(servico));
        try {
            dynamo.updateItem(r -> r.tableName(tabelas.catalogo()).key(chave(CONTADOR, DADOS))
                    .updateExpression("SET valor = :id")
                    .conditionExpression("attribute_not_exists(valor) OR valor < :id")
                    .expressionAttributeValues(Map.of(":id", n(servico.id()))));
        } catch (ConditionalCheckFailedException e) {
            // contador já está na frente
        }
        return criado;
    }

    // peças e insumos

    public Optional<Produto> buscarProduto(TipoItem tipo, String sku) {
        List<Map<String, AttributeValue>> itens = consultar(QueryRequest.builder().tableName(tabelas.catalogo())
                .keyConditionExpression("pk = :p")
                .expressionAttributeValues(Map.of(":p", s(Produto.chave(tipo, sku)))).build());
        Optional<Map<String, AttributeValue>> dados = itens.stream().filter(i -> DADOS.equals(texto(i, SK))).findFirst();
        if (dados.isEmpty()) return Optional.empty();
        List<Aplicacao> aplicacoes = itens.stream().filter(i -> texto(i, SK).startsWith(APLICACAO))
                .map(CatalogoGateway::aplicacao).toList();
        return Optional.of(produto(dados.get()).toBuilder().aplicacoes(new ArrayList<>(aplicacoes)).build());
    }

    // sem as aplicações; o sku pode ser de peça ou de insumo
    public Optional<Produto> buscarPorSku(String sku) {
        return obter(Produto.chave(TipoItem.PECA, sku))
                .or(() -> obter(Produto.chave(TipoItem.INSUMO, sku)))
                .map(CatalogoGateway::produto);
    }

    public Optional<Produto> buscarPorEan(String ean) {
        return obter(EAN + ean).flatMap(p -> obter(texto(p, "produto"))).map(CatalogoGateway::produto);
    }

    public List<Produto> listarProdutos(TipoItem tipo, String categoria) {
        QueryRequest.Builder q = QueryRequest.builder().tableName(tabelas.catalogo()).indexName("gsi1");
        if (categoria == null) {
            q.keyConditionExpression("gsi1pk = :p").expressionAttributeValues(Map.of(":p", s(tipo.name())));
        } else {
            q.keyConditionExpression("gsi1pk = :p AND begins_with(gsi1sk, :c)")
                    .expressionAttributeValues(Map.of(":p", s(tipo.name()), ":c", s(categoria + "#")));
        }
        return consultar(q.build()).stream().map(CatalogoGateway::produto).toList();
    }

    // chave = TIPO#sku
    public Map<String, Produto> buscarProdutos(Collection<String> chaves) {
        Map<String, Produto> encontrados = new HashMap<>();
        List<String> lista = chaves.stream().distinct().toList();
        for (int i = 0; i < lista.size(); i += 100) {
            List<Map<String, AttributeValue>> keys = lista.subList(i, Math.min(i + 100, lista.size())).stream()
                    .map(c -> chave(c, DADOS)).toList();
            Map<String, KeysAndAttributes> pedido = Map.of(tabelas.catalogo(), KeysAndAttributes.builder().keys(keys).build());
            while (!pedido.isEmpty()) {
                var resposta = dynamo.batchGetItem(BatchGetItemRequest.builder().requestItems(pedido).build());
                resposta.responses().getOrDefault(tabelas.catalogo(), List.of())
                        .forEach(item -> encontrados.put(texto(item, PK), produto(item)));
                pedido = resposta.unprocessedKeys();
            }
        }
        return encontrados;
    }

    public void criarProduto(Produto p) {
        Transacao t = new Transacao()
                .add("produto", TransactWriteItem.builder().put(x -> x.tableName(tabelas.catalogo())
                        .item(itemProduto(p)).conditionExpression("attribute_not_exists(pk)")).build())
                .add("ean", putEan(p));
        p.getAplicacoes().forEach(a -> t.add("aplicacao", putAplicacao(p, a)));
        try {
            t.executar(dynamo);
        } catch (Transacao.FalhaDeCondicao e) {
            throw new ConflitoException(e.falhou("produto") ? "SKU já cadastrado" : "EAN já cadastrado");
        }
    }

    // estoque e categoria não mudam por aqui
    public void atualizarProduto(Produto atual, Produto novo) {
        Map<String, AttributeValue> valores = new HashMap<>();
        valores.put(":nome", s(novo.getNome()));
        valores.put(":preco", n(novo.getPreco()));
        valores.put(":min", n(novo.getEstoqueMinimo()));
        valores.put(":ean", s(novo.getEan()));
        StringBuilder expr = new StringBuilder("SET nome = :nome, preco = :preco, estoqueMinimo = :min, ean = :ean");
        if (novo.getQuantidadeEmbalagem() != null) {
            expr.append(", quantidadeEmbalagem = :qe");
            valores.put(":qe", n(novo.getQuantidadeEmbalagem()));
        }
        if (novo.getUnidadeDeMedida() != null) {
            expr.append(", unidadeDeMedida = :um");
            valores.put(":um", s(novo.getUnidadeDeMedida().name()));
        }
        Transacao t = new Transacao().add("produto", TransactWriteItem.builder().update(u -> u.tableName(tabelas.catalogo())
                .key(chave(atual.chave(), DADOS)).updateExpression(expr.toString())
                .conditionExpression("attribute_exists(pk)").expressionAttributeValues(valores)).build());
        if (!atual.getEan().equals(novo.getEan())) {
            t.add("ean-antigo", TransactWriteItem.builder().delete(d -> d.tableName(tabelas.catalogo())
                    .key(chave(EAN + atual.getEan(), DADOS))).build());
            t.add("ean", putEan(novo));
        }
        try {
            t.executar(dynamo);
        } catch (Transacao.FalhaDeCondicao e) {
            if (e.falhou("ean")) throw new ConflitoException("EAN já cadastrado");
            throw new NaoEncontradoException("Item não encontrado");
        }
    }

    public void removerProduto(Produto p) {
        Transacao t = new Transacao()
                .add("produto", TransactWriteItem.builder().delete(d -> d.tableName(tabelas.catalogo())
                        .key(chave(p.chave(), DADOS))
                        .conditionExpression("attribute_exists(pk) AND reservado = :zero")
                        .expressionAttributeValues(Map.of(":zero", n(0)))).build())
                .add("ean", TransactWriteItem.builder().delete(d -> d.tableName(tabelas.catalogo())
                        .key(chave(EAN + p.getEan(), DADOS))).build());
        p.getAplicacoes().forEach(a -> t.add("aplicacao", TransactWriteItem.builder().delete(d -> d
                .tableName(tabelas.catalogo()).key(chave(p.chave(), skAplicacao(a)))).build()));
        try {
            t.executar(dynamo);
        } catch (Transacao.FalhaDeCondicao e) {
            throw new ConflitoException("Item com estoque reservado não pode ser removido");
        }
    }

    public void adicionarAplicacao(Produto p, Aplicacao a) {
        if (!putSeNaoExiste(putAplicacao(p, a).put().item())) {
            throw new ConflitoException("Aplicação já cadastrada para o modelo e ano inicial");
        }
    }

    public void removerAplicacao(Produto p, Long modeloId, Integer anoInicio) {
        try {
            dynamo.deleteItem(r -> r.tableName(tabelas.catalogo())
                    .key(chave(p.chave(), APLICACAO + modeloId + "#" + anoInicio))
                    .conditionExpression("attribute_exists(pk)"));
        } catch (ConditionalCheckFailedException e) {
            throw new NaoEncontradoException("Aplicação não encontrada");
        }
    }

    // aplicações do modelo, de uma categoria ou de todas (null); quem chama filtra o ano
    public List<Aplicavel> aplicaveis(Long modeloId, TipoItem tipo, String categoria) {
        return consultar(QueryRequest.builder().tableName(tabelas.catalogo()).indexName("gsi2")
                .keyConditionExpression("gsi2pk = :m AND begins_with(gsi2sk, :c)")
                .expressionAttributeValues(Map.of(":m", s("MODELO#" + modeloId), ":c", s(tipo + "#" + (categoria == null ? "" : categoria + "#"))))
                .build())
                .stream().map(i -> new Aplicavel(texto(i, PK), aplicacao(i))).toList();
    }

    public record Aplicavel(String chaveProduto, Aplicacao aplicacao) {}

    public boolean semearProduto(Produto p) {
        boolean criado = putSeNaoExiste(itemProduto(p));
        if (criado) putSeNaoExiste(putEan(p).put().item());
        p.getAplicacoes().forEach(a -> putSeNaoExiste(putAplicacao(p, a).put().item()));
        return criado;
    }

    // versão do arquivo de seed que já foi carregada inteira
    public boolean seedCarregado(String versao) {
        return obter(SEED).map(i -> versao.equals(texto(i, "versao"))).orElse(false);
    }

    public void marcarSeed(String versao) {
        dynamo.putItem(r -> r.tableName(tabelas.catalogo()).item(item(SEED, DADOS).s("versao", versao).mapa()));
    }

    // estoque

    public Produto entrada(Produto p, int quantidade) {
        return movimentar(p, "SET estoque = estoque + :q, disponivel = disponivel + :q", "attribute_exists(pk)", quantidade);
    }

    public Produto saida(Produto p, int quantidade) {
        try {
            return movimentar(p, "SET estoque = estoque - :q, disponivel = disponivel - :q",
                    "attribute_exists(pk) AND disponivel >= :q", quantidade);
        } catch (ConditionalCheckFailedException e) {
            throw new RegraException("Estoque disponível insuficiente: " + p.disponivel());
        }
    }

    private Produto movimentar(Produto p, String expr, String condicao, int quantidade) {
        var item = dynamo.updateItem(r -> r.tableName(tabelas.catalogo()).key(chave(p.chave(), DADOS))
                .updateExpression(expr).conditionExpression(condicao)
                .expressionAttributeValues(Map.of(":q", n(quantidade)))
                .returnValues(ReturnValue.ALL_NEW)).attributes();
        return produto(item);
    }

    // itens de transação usados na reserva, na baixa e na liberação

    public TransactWriteItem reservar(String chaveProduto, int quantidade) {
        return atualizar(chaveProduto, "SET reservado = reservado + :q, disponivel = disponivel - :q",
                "disponivel >= :q", Map.of(":q", n(quantidade)));
    }

    public TransactWriteItem liberar(String chaveProduto, int quantidade) {
        return atualizar(chaveProduto, "SET reservado = reservado - :q, disponivel = disponivel + :q",
                "attribute_exists(pk)", Map.of(":q", n(quantidade)));
    }

    public TransactWriteItem baixar(String chaveProduto, int quantidade) {
        return atualizar(chaveProduto, "SET estoque = estoque - :q, reservado = reservado - :q",
                "attribute_exists(pk)", Map.of(":q", n(quantidade)));
    }

    // entrada do que foi comprado e reserva de tudo; a condição garante que ninguém mexeu no saldo lido
    public TransactWriteItem comprarEReservar(String chaveProduto, int compra, int quantidade, int disponivelLido) {
        return atualizar(chaveProduto,
                "SET estoque = estoque + :c, reservado = reservado + :q, disponivel = disponivel + :d",
                "disponivel = :lido",
                Map.of(":c", n(compra), ":q", n(quantidade), ":d", n(compra - quantidade), ":lido", n(disponivelLido)));
    }

    private TransactWriteItem atualizar(String chaveProduto, String expr, String condicao, Map<String, AttributeValue> valores) {
        return TransactWriteItem.builder().update(u -> u.tableName(tabelas.catalogo())
                .key(chave(chaveProduto, DADOS)).updateExpression(expr)
                .conditionExpression(condicao).expressionAttributeValues(valores)).build();
    }

    // segredo do link de aquisição: o primeiro pod que sobe grava, os outros leem
    public String segredo(String candidato) {
        putSeNaoExiste(item("CONFIG#AQUISICAO", DADOS).s("segredo", candidato).mapa());
        return obter("CONFIG#AQUISICAO").map(i -> texto(i, "segredo")).orElseThrow();
    }

    // mapeamento

    private Map<String, AttributeValue> itemServico(Servico sv) {
        Map<String, AttributeValue> item = item(SERVICO + "#" + sv.id(), DADOS)
                .n("id", sv.id()).s("nome", sv.nome()).n("horasTecnicas", sv.horasTecnicas())
                .s("gsi1pk", SERVICO).s("gsi1sk", String.format("%010d", sv.id())).mapa();
        item.put("pecas", AttributeValue.fromL(sv.pecas().stream()
                .map(p -> AttributeValue.fromM(Map.of("tipoPeca", s(p.tipoPeca().name()), "quantidade", n(p.quantidade()))))
                .toList()));
        item.put("insumos", AttributeValue.fromL(sv.insumos().stream().map(i -> s(i.name())).toList()));
        return item;
    }

    private static Servico servico(Map<String, AttributeValue> i) {
        List<Servico.PecaNecessaria> pecas = i.get("pecas").l().stream()
                .map(p -> new Servico.PecaNecessaria(TipoPeca.valueOf(p.m().get("tipoPeca").s()),
                        Integer.valueOf(p.m().get("quantidade").n())))
                .toList();
        List<TipoInsumo> insumos = i.get("insumos").l().stream().map(v -> TipoInsumo.valueOf(v.s())).toList();
        return new Servico(longo(i, "id"), texto(i, "nome"), decimal(i, "horasTecnicas"), pecas, insumos);
    }

    private static Map<String, AttributeValue> itemProduto(Produto p) {
        return item(p.chave(), DADOS)
                .s("tipo", p.getTipo().name()).s("categoria", p.getCategoria())
                .s("sku", p.getSku()).s("ean", p.getEan()).s("nome", p.getNome()).n("preco", p.getPreco())
                .n("estoque", p.getEstoque()).n("reservado", p.getReservado()).n("disponivel", p.disponivel())
                .n("estoqueMinimo", p.getEstoqueMinimo())
                .n("quantidadeEmbalagem", p.getQuantidadeEmbalagem())
                .s("unidadeDeMedida", p.getUnidadeDeMedida() == null ? null : p.getUnidadeDeMedida().name())
                .s("gsi1pk", p.getTipo().name()).s("gsi1sk", p.getCategoria() + "#" + p.getSku())
                .mapa();
    }

    private static Produto produto(Map<String, AttributeValue> i) {
        String unidade = texto(i, "unidadeDeMedida");
        return Produto.builder()
                .tipo(TipoItem.valueOf(texto(i, "tipo"))).categoria(texto(i, "categoria"))
                .sku(texto(i, "sku")).ean(texto(i, "ean")).nome(texto(i, "nome")).preco(decimal(i, "preco"))
                .estoque(inteiro(i, "estoque")).reservado(inteiro(i, "reservado"))
                .estoqueMinimo(inteiro(i, "estoqueMinimo"))
                .quantidadeEmbalagem(decimal(i, "quantidadeEmbalagem"))
                .unidadeDeMedida(unidade == null ? null : UnidadeDeMedida.valueOf(unidade))
                .build();
    }

    private TransactWriteItem putEan(Produto p) {
        return TransactWriteItem.builder().put(x -> x.tableName(tabelas.catalogo())
                .item(item(EAN + p.getEan(), DADOS).s("produto", p.chave()).mapa())
                .conditionExpression("attribute_not_exists(pk)")).build();
    }

    private TransactWriteItem putAplicacao(Produto p, Aplicacao a) {
        Map<String, AttributeValue> item = item(p.chave(), skAplicacao(a))
                .n("modeloId", a.modeloId()).s("modelo", a.modelo()).n("anoInicio", a.anoInicio())
                .n("anoFim", a.anoFim()).n("quantidade", a.quantidade())
                .s("gsi2pk", "MODELO#" + a.modeloId())
                .s("gsi2sk", p.getTipo() + "#" + p.getCategoria() + "#" + p.getSku() + "#" + a.anoInicio())
                .mapa();
        return TransactWriteItem.builder().put(x -> x.tableName(tabelas.catalogo()).item(item)).build();
    }

    private static String skAplicacao(Aplicacao a) {
        return APLICACAO + a.modeloId() + "#" + a.anoInicio();
    }

    private static Aplicacao aplicacao(Map<String, AttributeValue> i) {
        return new Aplicacao(longo(i, "modeloId"), texto(i, "modelo"), inteiro(i, "anoInicio"),
                inteiro(i, "anoFim"), inteiro(i, "quantidade"));
    }

    private Optional<Map<String, AttributeValue>> obter(String pk) {
        var item = dynamo.getItem(r -> r.tableName(tabelas.catalogo()).key(chave(pk, DADOS))).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(item);
    }

    private boolean putSeNaoExiste(Map<String, AttributeValue> item) {
        try {
            dynamo.putItem(r -> r.tableName(tabelas.catalogo()).item(item).conditionExpression("attribute_not_exists(pk)"));
            return true;
        } catch (ConditionalCheckFailedException e) {
            return false;
        }
    }

    private List<Map<String, AttributeValue>> consultar(QueryRequest q) {
        List<Map<String, AttributeValue>> itens = new ArrayList<>();
        Map<String, AttributeValue> inicio = null;
        do {
            QueryResponse r = dynamo.query(inicio == null ? q : q.toBuilder().exclusiveStartKey(inicio).build());
            itens.addAll(r.items());
            inicio = r.hasLastEvaluatedKey() && !r.lastEvaluatedKey().isEmpty() ? r.lastEvaluatedKey() : null;
        } while (inicio != null);
        return itens;
    }
}
