package com.grupo52.execution.integracao;

import com.grupo52.execution.config.SeedCatalogo;
import com.grupo52.execution.domain.enums.TipoItem;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SeedIntegracaoTest extends IntegracaoBase {

    @Autowired
    private SeedCatalogo seed;

    @Test
    void itemRemovidoNaoVoltaNaProximaSubida() throws Exception {
        catalogo.remover(TipoItem.INSUMO, "COLA_JUNTA_001");
        seed.run(null);
        assertThat(catalogoGateway.buscarProduto(TipoItem.INSUMO, "COLA_JUNTA_001")).isEmpty();

        // arquivo novo: volta a criar o que falta, sem mexer no saldo do que existe
        int antes = produto(TipoItem.PECA, "PALHETA_002").getEstoque();
        postJson("/estoque/entrada", "{\"sku\":\"PALHETA_002\",\"quantidade\":3}").andExpect(status().isOk());
        catalogoGateway.marcarSeed("outra");
        seed.run(null);
        assertThat(produto(TipoItem.INSUMO, "COLA_JUNTA_001").getEstoque()).isEqualTo(25);
        assertThat(produto(TipoItem.PECA, "PALHETA_002").getEstoque()).isEqualTo(antes + 3);
    }

    // corolla 2020: radiador zerado e só um amortecedor, os dois casos de demonstração
    @Test
    void faltaDePecaDoSeedPedeAquisicao() throws Exception {
        assertThat(reservar(19)).isEqualTo("AquisicaoNecessaria");
        assertThat(reservar(14)).isEqualTo("AquisicaoNecessaria");
        assertThat(reservar(1, 4)).isEqualTo("ItensReservados");
    }

    @Test
    void servicoSemItensPassaDireto() throws Exception {
        assertThat(reservar(10)).isEqualTo("ItensReservados");
    }

    private String reservar(Integer... servicos) throws Exception {
        long os = proximo();
        String corpo = "{\"servicos\":" + List.of(servicos) + "}";
        comando("IniciarDiagnostico", os, "{\"veiculo\":{\"placa\":\"ABC1A23\",\"modeloId\":1,\"modelo\":\"Corolla\",\"ano\":2020}}");
        postJson("/execucoes/" + os + "/diagnostico", corpo).andExpect(status().isOk());
        comando("ReservarItens", os, corpo);
        mvc.perform(get("/execucoes/" + os)).andExpect(jsonPath("$.servicos.length()").value(servicos.length));
        return tiposDasRespostas(os).getLast();
    }
}
