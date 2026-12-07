package com.grupo52.execution.domain;

import com.grupo52.execution.domain.enums.StatusExecucao;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.exception.StatusInvalidoException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static com.grupo52.execution.domain.enums.StatusExecucao.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExecucaoTest {

    private static final Instant AGORA = Instant.parse("2026-12-07T10:00:00Z");

    private static Execucao em(StatusExecucao status) {
        return Execucao.builder().osId(1L).status(status).build();
    }

    private static ServicoDiagnosticado servico(long id, String sku, int q) {
        return new ServicoDiagnosticado(id, "s" + id, BigDecimal.ONE, new BigDecimal("70.00"),
                List.of(new ItemDiagnosticado(sku, "item", TipoItem.PECA, q, new BigDecimal("10.00"))));
    }

    @Test
    void aprovaSoOQueFoiDiagnosticadoESomaPorItem() {
        Execucao e = Execucao.nova(1L, "s", "c", null, "obs", AGORA);
        e.concluirDiagnostico(List.of(servico(1, "A", 2), servico(2, "A", 1), servico(3, "B", 5)), " ", AGORA);
        assertThat(e.getObservacoes()).isEqualTo("obs");
        e.aprovar(List.of(1L, 2L, 2L, 99L));
        assertThat(e.getAprovados()).containsExactly(1L, 2L);
        assertThat(e.itensAprovados()).containsExactly(java.util.Map.entry("PECA#A", 3));
        // 3 x 70 + 8 x 10
        assertThat(e.total()).isEqualByComparingTo("290.00");
    }

    @Test
    void transicoesInvalidas() {
        assertThatThrownBy(() -> em(DIAGNOSTICADA).concluirDiagnostico(List.of(), null, AGORA))
                .isInstanceOf(StatusInvalidoException.class).hasMessageContaining("DIAGNOSTICADA");
        assertThatThrownBy(() -> em(RESERVADA).aguardarAquisicao(List.of(), AGORA)).isInstanceOf(StatusInvalidoException.class);
        assertThatThrownBy(() -> em(NA_FILA).reservar(AGORA)).isInstanceOf(StatusInvalidoException.class);
        assertThatThrownBy(() -> em(RESERVADA).recusarAquisicao(AGORA)).isInstanceOf(StatusInvalidoException.class);
        assertThatThrownBy(() -> em(DIAGNOSTICADA).enfileirar(AGORA)).isInstanceOf(StatusInvalidoException.class);
        assertThatThrownBy(() -> em(RESERVADA).iniciar(AGORA)).isInstanceOf(StatusInvalidoException.class);
        assertThatThrownBy(() -> em(NA_FILA).finalizar(AGORA)).isInstanceOf(StatusInvalidoException.class);
    }

    @Test
    void compensacoes() {
        assertThat(em(AQUISICAO_RECUSADA).liberarReservas("m", AGORA)).isTrue();
        assertThat(em(NA_FILA).liberarReservas("m", AGORA)).isFalse();
        assertThat(em(EM_EXECUCAO).cancelar("m", AGORA)).isTrue();
        assertThat(em(DIAGNOSTICADA).cancelar("m", AGORA)).isFalse();
        assertThat(em(FINALIZADA).encerrar("m", AGORA)).isFalse();
        assertThat(em(CANCELADA).encerrar("m", AGORA)).isFalse();
        Execucao e = em(EM_DIAGNOSTICO);
        assertThat(e.encerrar("m", AGORA)).isTrue();
        assertThat(e.getStatus()).isEqualTo(ENCERRADA);
        assertThat(e.getMotivo()).isEqualTo("m");
    }

    @Test
    void jaPassouDe() {
        assertThat(em(FINALIZADA).jaPassouDe(RESERVADA)).isTrue();
        assertThat(em(AGUARDANDO_AQUISICAO).jaPassouDe(RESERVADA)).isFalse();
        assertThat(em(EM_EXECUCAO).jaPassouDe(NA_FILA)).isTrue();
        assertThat(em(RESERVADA).jaPassouDe(NA_FILA)).isFalse();
        assertThat(em(CANCELADA).jaPassouDe(CANCELADA)).isTrue();
    }

    @Test
    void produto() {
        Produto p = Produto.builder().tipo(TipoItem.INSUMO).sku("X").estoque(5).reservado(2).estoqueMinimo(3).build();
        assertThat(p.chave()).isEqualTo("INSUMO#X");
        assertThat(p.disponivel()).isEqualTo(3);
        assertThat(p.abaixoDoMinimo()).isFalse();
        assertThat(new ItemFaltante("X", "x", 5, 2).comprar()).isEqualTo(3);
        Aplicacao a = new Aplicacao(1L, "Corolla", 2014, 2020, 1);
        assertThat(a.atende(1L, 2014)).isTrue();
        assertThat(a.atende(1L, 2021)).isFalse();
        assertThat(a.atende(2L, 2015)).isFalse();
    }
}
