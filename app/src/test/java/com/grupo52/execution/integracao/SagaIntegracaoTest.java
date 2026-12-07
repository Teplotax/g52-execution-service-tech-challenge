package com.grupo52.execution.integracao;

import com.grupo52.execution.domain.enums.StatusExecucao;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.messaging.MensagemDuplicada;
import com.grupo52.execution.usecase.AquisicaoNotificador;
import com.grupo52.execution.usecase.ExecucaoUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SagaIntegracaoTest extends IntegracaoBase {

    @Autowired
    private ExecucaoUseCase execucoes;

    @Autowired
    private AquisicaoNotificador notificador;

    private StatusExecucao situacao(long osId) {
        return execucoes.buscar(osId).getStatus();
    }

    private String servicos(Cenario c) {
        return "{\"servicos\":[" + c.servicoId() + "]}";
    }

    @Test
    void fluxoCompletoComBaixaNoEstoque() throws Exception {
        Cenario c = cenario(10, 2);
        iniciarDiagnostico(c);
        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);

        diagnosticar(c).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DIAGNOSTICADA"))
                .andExpect(jsonPath("$.observacoes").value("barulho"))
                .andExpect(jsonPath("$.servicos[0].itens.length()").value(2))
                // 2,5h x 70 + 2 x 450 + 3 x 25
                .andExpect(jsonPath("$.total").value(1150.0));

        comando("ReservarItens", c.osId(), servicos(c));
        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.RESERVADA);
        assertThat(produto(TipoItem.PECA, c.sku()).getReservado()).isEqualTo(2);
        assertThat(produto(TipoItem.INSUMO, c.skuInsumo()).getReservado()).isEqualTo(3);

        // outro ReservarItens (nova mensagem) só repete a resposta
        comando("ReservarItens", c.osId(), servicos(c));
        assertThat(produto(TipoItem.PECA, c.sku()).getReservado()).isEqualTo(2);

        comando("LiberarParaExecucao", c.osId(), "{}");
        comando("LiberarParaExecucao", c.osId(), "{}");
        mvc.perform(get("/execucoes")).andExpect(status().isOk())
                .andExpect(content().string(containsString("\"osId\":" + c.osId())));

        mvc.perform(post("/execucoes/" + c.osId() + "/iniciar")).andExpect(jsonPath("$.status").value("EM_EXECUCAO"));
        mvc.perform(post("/execucoes/" + c.osId() + "/finalizar")).andExpect(jsonPath("$.status").value("FINALIZADA"));

        var radiador = produto(TipoItem.PECA, c.sku());
        assertThat(radiador.getEstoque()).isEqualTo(8);
        assertThat(radiador.getReservado()).isZero();
        assertThat(radiador.disponivel()).isEqualTo(8);
        assertThat(produto(TipoItem.INSUMO, c.skuInsumo()).getEstoque()).isEqualTo(97);

        assertThat(tiposDasRespostas(c.osId())).containsExactly("DiagnosticoIniciado", "DiagnosticoConcluido",
                "ItensReservados", "ItensReservados", "ExecucaoEnfileirada", "ExecucaoEnfileirada",
                "ExecucaoIniciada", "ExecucaoFinalizada");

        List<JsonNode> respostas = respostas(c.osId());
        JsonNode concluido = respostas.get(1);
        assertThat(concluido.get("correlationId").asString()).isEqualTo("corr-" + c.osId());
        assertThat(concluido.get("producer").asString()).isEqualTo("execution-service");
        assertThat(concluido.at("/payload/precoHora").asDouble()).isEqualTo(70.0);
        assertThat(concluido.at("/payload/servicos/0/precoHoras").asDouble()).isEqualTo(175.0);
        JsonNode reservados = respostas.get(2).get("payload");
        assertThat(reservados.at("/servicos/0").asLong()).isEqualTo(c.servicoId());
        assertThat(reservados.get("itens")).hasSize(2);
    }

    @Test
    void mensagemRepetidaEDescartada() {
        Cenario c = cenario(10, 1);
        String id = UUID.randomUUID().toString();
        String corpo = envelope(id, "IniciarDiagnostico", c.osId(),
                "{\"veiculo\":{\"placa\":\"ABC1D23\",\"modeloId\":1,\"modelo\":\"Corolla\",\"ano\":2020}}");
        despachante.processar(corpo);
        assertThatThrownBy(() -> despachante.processar(corpo)).isInstanceOf(MensagemDuplicada.class);
        assertThat(tiposDasRespostas(c.osId())).containsExactly("DiagnosticoIniciado");

        // IniciarDiagnostico de novo com outro id não recria a execução
        iniciarDiagnostico(c);
        assertThat(execucoes.buscar(c.osId()).getVeiculo().modelo()).isEqualTo("Corolla");
    }

    @Test
    void faltaDePecaPedeAquisicaoEConfirmacaoCompraSoOQueFalta() throws Exception {
        Cenario c = cenario(1, 3);
        iniciarDiagnostico(c);
        diagnosticar(c).andExpect(status().isOk());

        comando("ReservarItens", c.osId(), servicos(c));
        var e = execucoes.buscar(c.osId());
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.AGUARDANDO_AQUISICAO);
        assertThat(e.getFaltantes()).singleElement().satisfies(f -> {
            assertThat(f.sku()).isEqualTo(c.sku());
            assertThat(f.comprar()).isEqualTo(2);
        });
        // nada fica reservado enquanto falta alguma coisa
        assertThat(produto(TipoItem.INSUMO, c.skuInsumo()).getReservado()).isZero();

        // repetido: mesma resposta, sem nova reserva
        comando("ReservarItens", c.osId(), servicos(c));

        String link = notificador.link(c.osId());
        String token = link.substring(link.indexOf("token=") + 6);
        String url = "/aquisicao/" + c.osId();
        mvc.perform(get(url).param("token", token)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Radiador " + c.osId())))
                .andExpect(content().string(containsString("decisao=confirmar")));
        mvc.perform(get(url).param("token", "xpto")).andExpect(status().isForbidden());
        mvc.perform(post(url).param("token", "xpto")).andExpect(status().isForbidden());

        mvc.perform(post(url).param("token", token).param("decisao", "confirmar")).andExpect(status().isOk())
                .andExpect(content().string(containsString("confirmada")));

        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.RESERVADA);
        var radiador = produto(TipoItem.PECA, c.sku());
        assertThat(radiador.getEstoque()).isEqualTo(3);
        assertThat(radiador.getReservado()).isEqualTo(3);
        assertThat(radiador.disponivel()).isZero();
        assertThat(produto(TipoItem.INSUMO, c.skuInsumo()).getReservado()).isEqualTo(3);

        // link usado de novo: não há mais aquisição pendente
        mvc.perform(get(url).param("token", token)).andExpect(status().isConflict());
        mvc.perform(post(url).param("token", token)).andExpect(status().isConflict());

        assertThat(tiposDasRespostas(c.osId())).containsExactly("DiagnosticoIniciado", "DiagnosticoConcluido",
                "AquisicaoNecessaria", "AquisicaoNecessaria", "ItensReservados");
        JsonNode faltantes = respostas(c.osId()).get(2).at("/payload/faltantes/0");
        assertThat(faltantes.get("necessario").asInt()).isEqualTo(3);
        assertThat(faltantes.get("disponivel").asInt()).isEqualTo(1);
    }

    @Test
    void aquisicaoRecusadaLiberaEEncerra() throws Exception {
        Cenario c = cenario(0, 1);
        iniciarDiagnostico(c);
        diagnosticar(c);
        comando("ReservarItens", c.osId(), servicos(c));

        String link = notificador.link(c.osId());
        String token = link.substring(link.indexOf("token=") + 6);
        mvc.perform(post("/aquisicao/" + c.osId()).param("token", token).param("decisao", "recusar"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("recusada")));
        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.AQUISICAO_RECUSADA);

        comando("LiberarReservas", c.osId(), "{\"motivo\":\"sem peça\"}");
        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.DIAGNOSTICADA);
        comando("EncerrarDiagnostico", c.osId(), "{\"motivo\":\"cliente desistiu\"}");
        var e = execucoes.buscar(c.osId());
        assertThat(e.getStatus()).isEqualTo(StatusExecucao.ENCERRADA);
        assertThat(e.getMotivo()).isEqualTo("cliente desistiu");
        // já encerrada: responde de novo sem mudar nada
        comando("EncerrarDiagnostico", c.osId(), "{}");

        assertThat(tiposDasRespostas(c.osId())).containsExactly("DiagnosticoIniciado", "DiagnosticoConcluido",
                "AquisicaoNecessaria", "AquisicaoRecusada", "ReservasLiberadas", "DiagnosticoEncerrado",
                "DiagnosticoEncerrado");
    }

    @Test
    void compensacoesDevolvemOEstoque() throws Exception {
        Cenario c = cenario(5, 2);
        iniciarDiagnostico(c);
        diagnosticar(c);
        comando("ReservarItens", c.osId(), servicos(c));
        assertThat(produto(TipoItem.PECA, c.sku()).disponivel()).isEqualTo(3);

        comando("LiberarReservas", c.osId(), "{\"motivo\":\"pagamento recusado\"}");
        assertThat(produto(TipoItem.PECA, c.sku()).disponivel()).isEqualTo(5);
        assertThat(produto(TipoItem.PECA, c.sku()).getReservado()).isZero();
        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.DIAGNOSTICADA);
        // de novo: nada para liberar, mas responde
        comando("LiberarReservas", c.osId(), "{}");

        // reserva outra vez e cancela depois de enfileirar
        comando("ReservarItens", c.osId(), servicos(c));
        comando("LiberarParaExecucao", c.osId(), "{}");
        comando("CancelarExecucao", c.osId(), "{\"motivo\":\"estorno\"}");
        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.CANCELADA);
        comando("CancelarExecucao", c.osId(), "{}");
        comando("LiberarReservas", c.osId(), "{}");
        assertThat(produto(TipoItem.PECA, c.sku()).disponivel()).isEqualTo(5);

        assertThat(tiposDasRespostas(c.osId())).containsExactly("DiagnosticoIniciado", "DiagnosticoConcluido",
                "ItensReservados", "ReservasLiberadas", "ReservasLiberadas", "ItensReservados", "ExecucaoEnfileirada",
                "ExecucaoCancelada", "ExecucaoCancelada", "ReservasLiberadas");
    }

    @Test
    void compensacaoDeOsDesconhecidaRespondeMesmoAssim() {
        long osId = proximo();
        comando("CancelarExecucao", osId, "{}");
        comando("LiberarReservas", osId, "{}");
        comando("EncerrarDiagnostico", osId, "{}");
        assertThat(tiposDasRespostas(osId)).containsExactly("ExecucaoCancelada", "ReservasLiberadas", "DiagnosticoEncerrado");
        assertThat(respostas(osId).getFirst().get("sagaId").asString()).isEqualTo("saga-" + osId);
    }

    @Test
    void comandosForaDeHoraSaoIgnorados() throws Exception {
        long desconhecida = proximo();
        String id = comando("ReservarItens", desconhecida, "{\"servicos\":[1]}");
        comando("LiberarParaExecucao", desconhecida, "{}");
        // conta como processada mesmo sem fazer nada
        assertThatThrownBy(() -> despachante.processar(envelope(id, "ReservarItens", desconhecida, "{}")))
                .isInstanceOf(MensagemDuplicada.class);

        Cenario c = cenario(5, 1);
        iniciarDiagnostico(c);
        comando("ReservarItens", c.osId(), servicos(c));
        comando("LiberarParaExecucao", c.osId(), "{}");
        comando("ComandoNovo", c.osId(), "{}");
        despachante.processar("{\"type\":\"ReservarItens\"}");
        assertThat(situacao(c.osId())).isEqualTo(StatusExecucao.EM_DIAGNOSTICO);
        assertThat(tiposDasRespostas(c.osId())).containsExactly("DiagnosticoIniciado");
        assertThat(tiposDasRespostas(desconhecida)).isEmpty();
    }

    @Test
    void errosDasRotasDoMecanico() throws Exception {
        mvc.perform(get("/execucoes/" + proximo())).andExpect(status().isNotFound());

        Cenario c = cenario(5, 1);
        iniciarDiagnostico(c);
        mvc.perform(post("/execucoes/" + c.osId() + "/iniciar")).andExpect(status().isUnprocessableContent());
        postJson("/execucoes/" + c.osId() + "/diagnostico", "{\"servicos\":[]}").andExpect(status().isBadRequest());
        postJson("/execucoes/" + c.osId() + "/diagnostico", "{\"servicos\":[999999]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Serviço 999999 não encontrado"));
        // serviço 1 (troca de óleo) não tem filtro para o modelo do cenário
        postJson("/execucoes/" + c.osId() + "/diagnostico", "{\"servicos\":[1]}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(containsString("Nenhum item do tipo FILTRO_OLEO")));

        diagnosticar(c).andExpect(status().isOk());
        diagnosticar(c).andExpect(status().isUnprocessableContent());

        mvc.perform(get("/execucoes").param("status", "DIAGNOSTICADA")).andExpect(status().isOk())
                .andExpect(content().string(containsString("\"osId\":" + c.osId())));
        mvc.perform(get("/aquisicao/" + c.osId()).param("token", notificador.link(c.osId()).split("token=")[1]))
                .andExpect(status().isConflict());
        long semExecucao = proximo();
        String token = notificador.link(semExecucao).split("token=")[1];
        mvc.perform(get("/aquisicao/" + semExecucao).param("token", token)).andExpect(status().isNotFound());
        mvc.perform(post("/aquisicao/" + semExecucao).param("token", token)).andExpect(status().isNotFound());
    }

    @Test
    void diagnosticoPrefereItemComSaldo() throws Exception {
        Cenario c = cenario(0, 1);
        // segundo radiador para o mesmo modelo, com saldo
        postJson("/pecas", """
                {"sku":"RAD-%dB","ean":"%s","nome":"Radiador alternativo","tipoPeca":"RADIADOR","preco":500.00,
                 "estoque":4,"estoqueMinimo":1,
                 "aplicacoes":[{"modeloId":%d,"modelo":"x","anoInicio":2018,"anoFim":2022,"quantidade":1}]}
                """.formatted(c.osId(), ean(c.osId() + 700_000), c.osId())).andExpect(status().isCreated());
        iniciarDiagnostico(c);
        diagnosticar(c).andExpect(jsonPath("$.servicos[0].itens[0].sku").value("RAD-" + c.osId() + "B"));
    }
}
