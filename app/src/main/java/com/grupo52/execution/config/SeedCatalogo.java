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
import org.springframework.util.DigestUtils;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

// catálogo inicial igual em todos os ambientes; carrega uma vez por versão do arquivo e só cria o que não existe
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.seed.carregar", havingValue = "true", matchIfMissing = true)
public class SeedCatalogo implements ApplicationRunner {

    private static final int PARALELO = 8;

    private final CatalogoGateway catalogo;
    private final ObjectMapper json;

    record Arquivo(List<Servico> servicos, List<Item> pecas, List<Item> insumos) {

        List<Produto> produtos() {
            return Stream.concat(pecas.stream(), insumos.stream()).map(Item::produto).toList();
        }
    }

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
    public void run(ApplicationArguments args) throws Exception {
        byte[] conteudo = new ClassPathResource("seed/catalogo.json").getContentAsByteArray();
        String versao = DigestUtils.md5DigestAsHex(conteudo);
        if (catalogo.seedCarregado(versao)) {
            log.info("seed do catálogo já carregado");
            return;
        }
        Arquivo arquivo = json.readValue(conteudo, Arquivo.class);
        long servicos = arquivo.servicos().stream().filter(catalogo::semearServico).count();
        List<Callable<Boolean>> cargas = arquivo.produtos().stream()
                .<Callable<Boolean>>map(p -> () -> catalogo.semearProduto(p)).toList();
        int produtos = 0;
        // são milhares de aplicações, uma por uma demora
        try (var pool = Executors.newFixedThreadPool(PARALELO)) {
            for (var carga : pool.invokeAll(cargas)) {
                if (carga.get()) produtos++;
            }
        }
        catalogo.marcarSeed(versao);
        log.info("seed do catálogo: {} serviços e {} itens novos", servicos, produtos);
    }
}
