package com.grupo52.execution.domain;

import com.grupo52.execution.domain.enums.StatusExecucao;
import com.grupo52.execution.exception.StatusInvalidoException;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeMap;

import static com.grupo52.execution.domain.enums.StatusExecucao.*;

// diagnóstico e andamento de uma OS; versao é o lock otimista no dynamo
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor
@NoArgsConstructor
public class Execucao {

    private Long osId;
    private String sagaId;
    private String correlationId;
    private StatusExecucao status;
    private Veiculo veiculo;
    private String observacoes;

    @Builder.Default
    private List<ServicoDiagnosticado> servicos = new ArrayList<>();

    @Builder.Default
    private List<Long> aprovados = new ArrayList<>();

    @Builder.Default
    private List<ItemFaltante> faltantes = new ArrayList<>();

    private String motivo;
    private Instant criadaEm;
    private Instant atualizadaEm;
    private long versao;

    public static Execucao nova(Long osId, String sagaId, String correlationId, Veiculo veiculo, String observacoes, Instant agora) {
        return Execucao.builder()
                .osId(osId).sagaId(sagaId).correlationId(correlationId)
                .status(EM_DIAGNOSTICO).veiculo(veiculo).observacoes(observacoes)
                .criadaEm(agora).atualizadaEm(agora)
                .build();
    }

    public void concluirDiagnostico(List<ServicoDiagnosticado> diagnostico, String observacoes, Instant agora) {
        exigir(Set.of(EM_DIAGNOSTICO), "registrar o diagnóstico");
        servicos = new ArrayList<>(diagnostico);
        if (observacoes != null && !observacoes.isBlank()) this.observacoes = observacoes;
        mudar(DIAGNOSTICADA, agora);
    }

    // só os serviços que vieram do diagnóstico; id desconhecido é ignorado
    public void aprovar(List<Long> servicoIds) {
        Set<Long> diagnosticados = new HashSet<>(servicos.stream().map(ServicoDiagnosticado::servicoId).toList());
        aprovados = servicoIds.stream().filter(diagnosticados::contains).distinct().toList();
    }

    // soma por produto (TIPO#sku) dos serviços aprovados
    public Map<String, Integer> itensAprovados() {
        Map<String, Integer> itens = new TreeMap<>();
        servicos.stream()
                .filter(s -> aprovados.contains(s.servicoId()))
                .flatMap(s -> s.itens().stream())
                .forEach(i -> itens.merge(Produto.chave(i.tipo(), i.sku()), i.quantidade(), Integer::sum));
        return itens;
    }

    public BigDecimal total() {
        return servicos.stream().map(ServicoDiagnosticado::total).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void aguardarAquisicao(List<ItemFaltante> itens, Instant agora) {
        exigir(Set.of(DIAGNOSTICADA), "pedir aquisição");
        faltantes = new ArrayList<>(itens);
        mudar(AGUARDANDO_AQUISICAO, agora);
    }

    public void reservar(Instant agora) {
        exigir(Set.of(DIAGNOSTICADA, AGUARDANDO_AQUISICAO), "reservar itens");
        faltantes = new ArrayList<>();
        mudar(RESERVADA, agora);
    }

    public void recusarAquisicao(Instant agora) {
        exigir(Set.of(AGUARDANDO_AQUISICAO), "recusar a aquisição");
        mudar(AQUISICAO_RECUSADA, agora);
    }

    public void enfileirar(Instant agora) {
        exigir(Set.of(RESERVADA), "liberar para execução");
        mudar(NA_FILA, agora);
    }

    public void iniciar(Instant agora) {
        exigir(Set.of(NA_FILA), "iniciar a execução");
        mudar(EM_EXECUCAO, agora);
    }

    public void finalizar(Instant agora) {
        exigir(Set.of(EM_EXECUCAO), "finalizar a execução");
        mudar(FINALIZADA, agora);
    }

    // compensações: nunca falham por regra, no máximo não mudam nada
    public boolean liberarReservas(String motivo, Instant agora) {
        faltantes = new ArrayList<>();
        if (status == RESERVADA || status == AGUARDANDO_AQUISICAO || status == AQUISICAO_RECUSADA) {
            this.motivo = motivo;
            mudar(DIAGNOSTICADA, agora);
            return true;
        }
        return false;
    }

    public boolean cancelar(String motivo, Instant agora) {
        if (status == RESERVADA || status == NA_FILA || status == EM_EXECUCAO) {
            this.motivo = motivo;
            mudar(CANCELADA, agora);
            return true;
        }
        return false;
    }

    public boolean encerrar(String motivo, Instant agora) {
        if (status == FINALIZADA || status == CANCELADA || status == ENCERRADA) return false;
        this.motivo = motivo;
        mudar(ENCERRADA, agora);
        return true;
    }

    public boolean jaPassouDe(StatusExecucao alvo) {
        return switch (alvo) {
            case RESERVADA -> Set.of(RESERVADA, NA_FILA, EM_EXECUCAO, FINALIZADA).contains(status);
            case NA_FILA -> Set.of(NA_FILA, EM_EXECUCAO, FINALIZADA).contains(status);
            default -> status == alvo;
        };
    }

    private void exigir(Set<StatusExecucao> permitidos, String acao) {
        if (!permitidos.contains(status)) {
            throw new StatusInvalidoException("Não é possível " + acao + " com a execução em " + status);
        }
    }

    private void mudar(StatusExecucao novo, Instant agora) {
        status = novo;
        atualizadaEm = agora;
    }
}
