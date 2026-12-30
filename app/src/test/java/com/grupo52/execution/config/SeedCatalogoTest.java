package com.grupo52.execution.config;

import com.grupo52.execution.domain.Aplicacao;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.validation.EanValidator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class SeedCatalogoTest {

    private static SeedCatalogo.Arquivo seed;
    private static List<Produto> produtos;

    @BeforeAll
    static void ler() throws Exception {
        seed = JsonMapper.builder().build()
                .readValue(new ClassPathResource("seed/catalogo.json").getContentAsByteArray(), SeedCatalogo.Arquivo.class);
        produtos = seed.produtos();
    }

    @Test
    void skusEEansValidosESemRepetir() {
        EanValidator ean = new EanValidator();
        assertThat(produtos).extracting(Produto::getSku).doesNotHaveDuplicates().allMatch(s -> s.matches("[A-Z0-9_-]{3,50}"));
        assertThat(produtos).extracting(Produto::getEan).doesNotHaveDuplicates().allMatch(e -> ean.isValid(e, null));
        assertThat(seed.servicos()).extracting(Servico::id).doesNotHaveDuplicates();
    }

    @Test
    void cadaModeloTemUmNomeSo() {
        Map<Long, Set<String>> nomes = produtos.stream().flatMap(p -> p.getAplicacoes().stream())
                .collect(Collectors.groupingBy(Aplicacao::modeloId, TreeMap::new, Collectors.mapping(Aplicacao::modelo, Collectors.toSet())));
        assertThat(nomes).hasSize(63).allSatisfy((id, n) -> assertThat(n).hasSize(1));
    }

    // senão o diagnóstico responde 422 no meio do atendimento
    @Test
    void todoServicoServeEmTodoModeloEAno() {
        Set<String> cobertura = new HashSet<>();
        Set<String> carros = new HashSet<>();
        for (Produto p : produtos) {
            for (Aplicacao a : p.getAplicacoes()) {
                for (int ano = a.anoInicio(); ano <= a.anoFim(); ano++) {
                    carros.add(a.modeloId() + "/" + ano);
                    cobertura.add(p.getCategoria() + "/" + a.modeloId() + "/" + ano);
                }
            }
        }
        for (Servico s : seed.servicos()) {
            Stream.concat(s.pecas().stream().map(x -> x.tipoPeca().name()), s.insumos().stream().map(Enum::name))
                    .forEach(tipo -> assertThat(carros).as(s.nome() + ", " + tipo)
                            .allMatch(carro -> cobertura.contains(tipo + "/" + carro)));
        }
    }
}
