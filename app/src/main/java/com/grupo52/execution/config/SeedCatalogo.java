package com.grupo52.execution.config;

import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.domain.enums.TipoPeca;
import com.grupo52.execution.domain.enums.UnidadeDeMedida;
import com.grupo52.execution.gateway.CatalogoGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

// catálogo inicial igual em todos os ambientes; só cria o que não existe, então pode rodar a cada subida
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.carregar", havingValue = "true", matchIfMissing = true)
public class SeedCatalogo implements ApplicationRunner {

    private final CatalogoGateway catalogo;
    private final ObjectMapper json;

    record Arquivo(List<Servico> servicos, List<Item> pecas, List<Item> insumos) {}

    record Item(String sku, String ean, String nome, BigDecimal preco, Integer estoque, Integer estoqueMinimo,
                TipoPeca tipoPeca, TipoInsumo tipoInsumo, BigDecimal quantidadeEmbalagem,
                UnidadeDeMedida unidadeDeMedida, List<Aplicacao> aplicacoes) {

        Produto produto() {
            return Produto.builder()
                    .tipo(tipoPeca != null ? TipoItem.PECA : TipoItem.INSUMO)
                    .categoria(tipoPeca != null ? tipoPeca.name() : tipoInsumo.name())
                    .sku(sku).ean(ean).nome(nome).preco(preco).estoque(estoque).estoqueMinimo(estoqueMinimo)
                    .quantidadeEmbalagem(quantidadeEmbalagem).unidadeDeMedida(unidadeDeMedida)
                    .aplicacoes(new ArrayList<>(aplicacoes))
                    .build();
        }
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        Arquivo arquivo;
        try (InputStream in = new ClassPathResource("seed/catalogo.json").getInputStream()) {
            arquivo = json.readValue(in, Arquivo.class);
        }
        long servicos = arquivo.servicos().stream().filter(catalogo::semearServico).count();
        long produtos = java.util.stream.Stream.concat(arquivo.pecas().stream(), arquivo.insumos().stream())
                .map(Item::produto).filter(catalogo::semearProduto).count();
        log.info("seed do catálogo: {} serviços e {} itens novos", servicos, produtos);
    }
}
