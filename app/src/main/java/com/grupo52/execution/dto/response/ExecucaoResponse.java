package com.grupo52.execution.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.Veiculo;
import com.grupo52.execution.domain.enums.StatusExecucao;
import com.grupo52.execution.dto.evento.Eventos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ExecucaoResponse(Long osId, StatusExecucao status, Veiculo veiculo, String observacoes,
                               List<Eventos.ServicoPrecificado> servicos, BigDecimal total, List<Long> aprovados,
                               List<Eventos.Faltante> faltantes, String motivo, Instant criadaEm, Instant atualizadaEm) {

    public static ExecucaoResponse of(Execucao e) {
        return new ExecucaoResponse(e.getOsId(), e.getStatus(), e.getVeiculo(), e.getObservacoes(),
                Eventos.diagnosticoConcluido(e, BigDecimal.ZERO).servicos(), e.total(), e.getAprovados(),
                e.getFaltantes().stream().map(Eventos::faltante).toList(), e.getMotivo(), e.getCriadaEm(), e.getAtualizadaEm());
    }
}
