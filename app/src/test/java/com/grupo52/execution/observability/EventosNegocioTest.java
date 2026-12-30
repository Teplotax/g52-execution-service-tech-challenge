package com.grupo52.execution.observability;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EventosNegocioTest {

    @Test
    void falhaDeIntegracaoNaoLevaAMensagemDoErro() {
        assertThat(EventosNegocio.integracaoFalha("EMAIL", "Teste", new IllegalStateException("cliente@email.com")))
                .containsOnlyKeys("integracao", "operacao", "erro");
        Rastreio.marcar(null, null, 9L);
        assertThat(EventosNegocio.integracaoFalha("EMAIL", "Teste", new IllegalStateException())).containsEntry("osId", 9L);
        Rastreio.limpar();
    }

    @Test
    void mensagemQueFalhou() {
        assertThat(EventosNegocio.mensagemFalhou("ReservarItens", "s-1", 5, new IllegalStateException("x")))
                .containsEntry("tipo", "ReservarItens").containsEntry("sagaId", "s-1")
                .containsEntry("tentativa", 5).containsEntry("erro", "IllegalStateException");
        assertThat(EventosNegocio.mensagemFalhou("X", null, 1, new RuntimeException())).doesNotContainKey("sagaId");
    }
}
