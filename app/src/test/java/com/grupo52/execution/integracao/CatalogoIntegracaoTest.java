package com.grupo52.execution.integracao;

import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CatalogoIntegracaoTest extends IntegracaoBase {

    private static final String SERVICO = """
            {"nome":"Troca de pastilhas","horasTecnicas":1.5,"pecas":[{"tipoPeca":"PASTILHA_FREIO","quantidade":4}],
             "insumos":["FLUIDO_FREIO"]}
            """;

    @Test
    void servicosDoSeedECrud() throws Exception {
        mvc.perform(get("/servicos")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(greaterThanOrEqualTo(32)))
                .andExpect(jsonPath("$.content.length()").value(20))
                .andExpect(jsonPath("$.content[0].id").value(1));
        mvc.perform(get("/servicos").param("nome", " OLEO do ")).andExpect(jsonPath("$.content[*].id", contains(1, 28)));
        mvc.perform(get("/servicos/1")).andExpect(jsonPath("$.pecas[0].tipoPeca").value("FILTRO_OLEO"))
                .andExpect(jsonPath("$.insumos[0]").value("OLEO_MOTOR"));

        String corpo = postJson("/servicos", SERVICO).andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/servicos/")))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(corpo).get("id").asLong();
        org.assertj.core.api.Assertions.assertThat(id).isGreaterThan(32);

        putJson("/servicos/" + id, SERVICO.replace("1.5", "2.0")).andExpect(jsonPath("$.horasTecnicas").value(2.0));
        mvc.perform(delete("/servicos/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/servicos/" + id)).andExpect(status().isNotFound());
        mvc.perform(delete("/servicos/" + id)).andExpect(status().isNotFound());
        putJson("/servicos/" + id, SERVICO).andExpect(status().isNotFound());
        putJson("/servicos/1", "{\"nome\":\"<b>x</b>\",\"horasTecnicas\":1,\"pecas\":[],\"insumos\":[]}")
                .andExpect(status().isBadRequest());
        mvc.perform(get("/servicos/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void crudDePecaComAplicacoesEEan() throws Exception {
        long n = proximo();
        String sku = "PST-" + n;
        String ean = ean(n);
        String peca = """
                {"sku":"%s","ean":"%s","nome":"Pastilha teste","tipoPeca":"PASTILHA_FREIO","preco":120.00,
                 "estoque":6,"estoqueMinimo":2,
                 "aplicacoes":[{"modeloId":%d,"modelo":"Onix","anoInicio":2016,"anoFim":2020,"quantidade":4}]}
                """.formatted(sku, ean, n);
        postJson("/pecas", peca).andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoPeca").value("PASTILHA_FREIO"))
                .andExpect(jsonPath("$.disponivel").value(6))
                .andExpect(jsonPath("$.aplicacoes[0].modelo").value("Onix"));
        postJson("/pecas", peca).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("SKU já cadastrado"));
        postJson("/pecas", peca.replace(sku, sku + "X")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("EAN já cadastrado"));
        postJson("/pecas", peca.replace(ean, "7891234567890")).andExpect(status().isBadRequest());
        postJson("/pecas", peca.replace("\"anoFim\":2020", "\"anoFim\":2010")).andExpect(status().isBadRequest());

        mvc.perform(get("/pecas").param("tipoPeca", "PASTILHA_FREIO"))
                .andExpect(jsonPath("$.content[*].sku", hasItem(sku)))
                .andExpect(jsonPath("$.content[0].aplicacoes").doesNotExist());
        mvc.perform(get("/pecas").param("size", "100").param("page", "1")).andExpect(jsonPath("$.page").value(1));
        mvc.perform(get("/pecas").param("modeloId", "" + n)).andExpect(jsonPath("$.content[*].sku", contains(sku)));
        mvc.perform(get("/pecas").param("modeloId", "" + n).param("ano", "2021")).andExpect(jsonPath("$.totalElements").value(0));

        // troca o ean: o antigo deixa de achar o item
        String novoEan = ean(n + 900_000);
        putJson("/pecas/" + sku, """
                {"ean":"%s","nome":"Pastilha cerâmica","preco":130.00,"estoqueMinimo":3}
                """.formatted(novoEan)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Pastilha cerâmica"))
                .andExpect(jsonPath("$.tipoPeca").value("PASTILHA_FREIO"))
                .andExpect(jsonPath("$.estoque").value(6));
        mvc.perform(get("/estoque/ean/" + ean)).andExpect(status().isNotFound());
        mvc.perform(get("/estoque/ean/" + novoEan)).andExpect(jsonPath("$.sku").value(sku));
        putJson("/pecas/" + sku, """
                {"ean":"7891342010177","nome":"x","preco":1,"estoqueMinimo":0}
                """).andExpect(status().isConflict());
        putJson("/pecas/NAO-EXISTE", """
                {"ean":"%s","nome":"x","preco":1,"estoqueMinimo":0}
                """.formatted(novoEan)).andExpect(status().isNotFound());

        String aplicacao = "{\"modeloId\":%d,\"modelo\":\"Prisma\",\"anoInicio\":2017,\"anoFim\":2019,\"quantidade\":4}".formatted(n + 1);
        postJson("/pecas/" + sku + "/aplicacoes", aplicacao).andExpect(jsonPath("$.aplicacoes.length()").value(2));
        postJson("/pecas/" + sku + "/aplicacoes", aplicacao).andExpect(status().isConflict());
        mvc.perform(delete("/pecas/" + sku + "/aplicacoes/" + (n + 1) + "/2017")).andExpect(status().isNoContent());
        mvc.perform(delete("/pecas/" + sku + "/aplicacoes/" + (n + 1) + "/2017")).andExpect(status().isNotFound());

        mvc.perform(delete("/pecas/" + sku)).andExpect(status().isNoContent());
        mvc.perform(get("/pecas/" + sku)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Peça não encontrado"));
        mvc.perform(get("/estoque/ean/" + novoEan)).andExpect(status().isNotFound());
    }

    @Test
    void buscaPorTipoNomeEModelo() throws Exception {
        // corolla 2020
        mvc.perform(get("/pecas").param("modeloId", "1").param("ano", "2020").param("tipoPeca", "PNEU"))
                .andExpect(jsonPath("$.content[*].sku", contains("PNEU_004")));
        mvc.perform(get("/pecas").param("modeloId", "1").param("ano", "2010").param("tipoPeca", "PNEU"))
                .andExpect(jsonPath("$.content[*].sku", contains("PNEU_003")));
        mvc.perform(get("/pecas").param("modeloId", "1").param("nome", "amortecedor"))
                .andExpect(jsonPath("$.content[*].sku", contains("AMORT_DIANT_002", "AMORT_TRAS_002")));
        mvc.perform(get("/insumos").param("nome", "oleo de motor").param("size", "2").param("page", "2"))
                .andExpect(jsonPath("$.content[*].sku", contains("OLEO_MOTOR_5W40")))
                .andExpect(jsonPath("$.totalElements").value(5)).andExpect(jsonPath("$.totalPages").value(3));

        mvc.perform(get("/pecas").param("ano", "2020")).andExpect(status().isUnprocessableContent());
        for (String[] p : new String[][]{{"size", "0"}, {"size", "101"}, {"page", "-1"}, {"modeloId", "x"}}) {
            mvc.perform(get("/pecas").param(p[0], p[1])).andExpect(status().isBadRequest());
        }
    }

    @Test
    void pecaReservadaNaoPodeSerRemovida() throws Exception {
        Cenario c = cenario(5, 1);
        iniciarDiagnostico(c);
        diagnosticar(c);
        comando("ReservarItens", c.osId(), "{\"servicos\":[" + c.servicoId() + "]}");
        mvc.perform(delete("/pecas/" + c.sku())).andExpect(status().isConflict());
    }

    @Test
    void crudDeInsumo() throws Exception {
        long n = proximo();
        String sku = "FLU-" + n;
        postJson("/insumos", """
                {"sku":"%s","ean":"%s","nome":"Fluido DOT4 500ml","tipoInsumo":"FLUIDO_FREIO","preco":35.00,
                 "estoque":20,"estoqueMinimo":5,"quantidadeEmbalagem":500,"unidadeDeMedida":"ML"}
                """.formatted(sku, ean(n))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipoInsumo").value("FLUIDO_FREIO"))
                .andExpect(jsonPath("$.tipoPeca").doesNotExist())
                .andExpect(jsonPath("$.unidadeDeMedida").value("ML"));
        mvc.perform(get("/insumos").param("tipoInsumo", "FLUIDO_FREIO")).andExpect(jsonPath("$.content[*].sku", hasItem(sku)));
        mvc.perform(get("/insumos").param("tipoInsumo", "XPTO")).andExpect(status().isBadRequest());
        putJson("/insumos/" + sku, """
                {"ean":"%s","nome":"Fluido DOT4 1L","preco":60.00,"estoqueMinimo":5,"quantidadeEmbalagem":1,"unidadeDeMedida":"L"}
                """.formatted(ean(n))).andExpect(jsonPath("$.unidadeDeMedida").value("L"));
        postJson("/insumos/" + sku + "/aplicacoes", "{\"modeloId\":1,\"modelo\":\"Corolla\",\"anoInicio\":2014,\"anoFim\":2024,\"quantidade\":1}")
                .andExpect(status().isOk());
        mvc.perform(delete("/insumos/" + sku + "/aplicacoes/1/2014")).andExpect(status().isNoContent());
        mvc.perform(get("/insumos/" + sku)).andExpect(jsonPath("$.aplicacoes.length()").value(0));
        mvc.perform(delete("/insumos/" + sku)).andExpect(status().isNoContent());
        mvc.perform(get("/insumos/" + sku)).andExpect(jsonPath("$.message").value("Insumo não encontrado"));
        postJson("/insumos", "{\"sku\":\"x\"}").andExpect(status().isBadRequest());
        postJson("/insumos", "{").andExpect(status().isBadRequest());
    }

    @Test
    void estoque() throws Exception {
        Cenario c = cenario(3, 1);
        mvc.perform(get("/estoque").param("size", "5")).andExpect(jsonPath("$.content.length()").value(5))
                .andExpect(jsonPath("$.totalElements").value(greaterThanOrEqualTo(117)));
        postJson("/estoque/entrada", "{\"sku\":\"%s\",\"quantidade\":7}".formatted(c.sku()))
                .andExpect(jsonPath("$.estoque").value(10)).andExpect(jsonPath("$.disponivel").value(10));
        postJson("/estoque/saida", "{\"sku\":\"%s\",\"quantidade\":10}".formatted(c.sku()))
                .andExpect(jsonPath("$.estoque").value(0)).andExpect(jsonPath("$.abaixoDoMinimo").value(true));
        postJson("/estoque/saida", "{\"sku\":\"%s\",\"quantidade\":1}".formatted(c.sku()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Estoque disponível insuficiente: 0"));
        mvc.perform(get("/estoque").param("abaixoDoMinimo", "true").param("size", "100"))
                .andExpect(jsonPath("$.content[*].sku", hasItem(c.sku())))
                .andExpect(jsonPath("$.content[*].sku", not(hasItem(c.skuInsumo()))));
        postJson("/estoque/entrada", "{\"sku\":\"%s\",\"quantidade\":2}".formatted(c.skuInsumo()))
                .andExpect(jsonPath("$.tipo").value("INSUMO"));
        postJson("/estoque/entrada", "{\"sku\":\"NADA\",\"quantidade\":1}").andExpect(status().isNotFound());
        postJson("/estoque/entrada", "{\"sku\":\"NADA\",\"quantidade\":0}").andExpect(status().isBadRequest());
        mvc.perform(get("/estoque/ean/123")).andExpect(status().isBadRequest());
        mvc.perform(get("/rota/que/nao/existe")).andExpect(status().isNotFound());
    }
}
