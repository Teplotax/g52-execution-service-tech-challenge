package com.grupo52.execution.integracao;

import com.grupo52.execution.DynamoLocal;
import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.domain.Veiculo;
import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.domain.enums.TipoPeca;
import com.grupo52.execution.domain.enums.UnidadeDeMedida;
import com.grupo52.execution.gateway.CatalogoGateway;
import com.grupo52.execution.gateway.Tabelas;
import com.grupo52.execution.messaging.Despachante;
import com.grupo52.execution.usecase.CatalogoUseCase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

// o banco é compartilhado entre os testes; cada cenário usa um modelo de veículo e uma OS só dele
@SpringBootTest
@AutoConfigureMockMvc
@Import(DynamoLocal.class)
abstract class IntegracaoBase {

    private static final AtomicLong SEQ = new AtomicLong(5000);

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected Despachante despachante;

    @Autowired
    protected CatalogoUseCase catalogo;

    @Autowired
    protected CatalogoGateway catalogoGateway;

    @Autowired
    protected DynamoDbClient dynamo;

    @Autowired
    protected Tabelas tabelas;

    @Autowired
    protected ObjectMapper json;

    record Cenario(long osId, long servicoId, Veiculo veiculo, String sku, String skuInsumo) {}

    protected static long proximo() {
        return SEQ.incrementAndGet();
    }

    // peça de radiador e aditivo que só servem no modelo do cenário; o serviço pede `precisa` radiadores
    protected Cenario cenario(int estoque, int precisa) {
        long n = proximo();
        String modelo = "Modelo " + n;
        Aplicacao aplicacao = new Aplicacao(n, modelo, 2015, 2025, 3);
        catalogo.criar(Produto.builder().tipo(TipoItem.PECA).categoria(TipoPeca.RADIADOR.name())
                .sku("RAD-" + n).ean(ean(n)).nome("Radiador " + n).preco(new BigDecimal("450.00"))
                .estoque(estoque).estoqueMinimo(1).aplicacoes(new ArrayList<>(List.of(aplicacao))).build());
        catalogo.criar(Produto.builder().tipo(TipoItem.INSUMO).categoria(TipoInsumo.ADITIVO_RADIADOR.name())
                .sku("ADT-" + n).ean(ean(n + 500_000)).nome("Aditivo " + n).preco(new BigDecimal("25.00"))
                .estoque(100).estoqueMinimo(5).quantidadeEmbalagem(BigDecimal.ONE).unidadeDeMedida(UnidadeDeMedida.L)
                .aplicacoes(new ArrayList<>(List.of(aplicacao))).build());
        Servico s = catalogo.criarServico(new Servico(null, "Troca de radiador " + n, new BigDecimal("2.5"),
                List.of(new Servico.PecaNecessaria(TipoPeca.RADIADOR, precisa)), List.of(TipoInsumo.ADITIVO_RADIADOR)));
        return new Cenario(n, s.id(), new Veiculo("ABC1D23", n, modelo, 2020), "RAD-" + n, "ADT-" + n);
    }

    // 789 + 9 dígitos + verificador
    protected static String ean(long n) {
        String base = "789" + String.format("%09d", n);
        int soma = 0;
        for (int i = 0; i < 12; i++) soma += (base.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        return base + (10 - soma % 10) % 10;
    }

    protected String comando(String tipo, long osId, String payload) {
        String id = UUID.randomUUID().toString();
        despachante.processar(envelope(id, tipo, osId, payload));
        return id;
    }

    protected static String envelope(String messageId, String tipo, long osId, String payload) {
        return """
                {"messageId":"%s","type":"%s","sagaId":"saga-%d","osId":%d,"correlationId":"corr-%d",
                 "occurredAt":"2026-12-07T10:00:00Z","producer":"os-service","payload":%s}
                """.formatted(messageId, tipo, osId, osId, osId, payload);
    }

    protected void iniciarDiagnostico(Cenario c) {
        comando("IniciarDiagnostico", c.osId(), """
                {"veiculo":{"placa":"ABC1D23","modeloId":%d,"modelo":"%s","ano":2020},"observacoes":"barulho"}
                """.formatted(c.veiculo().modeloId(), c.veiculo().modelo()));
    }

    protected ResultActions diagnosticar(Cenario c) throws Exception {
        return postJson("/execucoes/" + c.osId() + "/diagnostico", "{\"servicos\":[" + c.servicoId() + "]}");
    }

    // respostas gravadas na outbox para a OS, na ordem em que foram criadas
    protected List<JsonNode> respostas(long osId) {
        List<JsonNode> lista = new ArrayList<>();
        dynamo.scanPaginator(r -> r.tableName(tabelas.mensagens())
                        .filterExpression("direcao = :d").expressionAttributeValues(Map.of(":d", AttributeValue.fromS("SAIDA"))))
                .items().forEach(i -> {
                    JsonNode corpo = json.readTree(i.get("corpo").s());
                    if (corpo.get("osId").asLong() == osId) lista.add(corpo);
                });
        lista.sort(Comparator.comparing((JsonNode n) -> n.get("occurredAt").asString()));
        return lista;
    }

    protected List<String> tiposDasRespostas(long osId) {
        return respostas(osId).stream().map(n -> n.get("type").asString()).toList();
    }

    protected Produto produto(TipoItem tipo, String sku) {
        return catalogo.buscar(tipo, sku);
    }

    protected ResultActions postJson(String url, String corpo) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    protected ResultActions putJson(String url, String corpo) throws Exception {
        return mvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }
}
