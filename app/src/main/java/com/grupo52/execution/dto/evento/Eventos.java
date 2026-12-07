package com.grupo52.execution.dto.evento;

import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.ItemFaltante;
import com.grupo52.execution.domain.ServicoDiagnosticado;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

// tipos e payloads das respostas para o orquestrador (docs/arquitetura/mensagens.md)
public final class Eventos {

    public static final String DIAGNOSTICO_INICIADO = "DiagnosticoIniciado";
    public static final String DIAGNOSTICO_CONCLUIDO = "DiagnosticoConcluido";
    public static final String ITENS_RESERVADOS = "ItensReservados";
    public static final String AQUISICAO_NECESSARIA = "AquisicaoNecessaria";
    public static final String AQUISICAO_RECUSADA = "AquisicaoRecusada";
    public static final String EXECUCAO_ENFILEIRADA = "ExecucaoEnfileirada";
    public static final String EXECUCAO_INICIADA = "ExecucaoIniciada";
    public static final String EXECUCAO_FINALIZADA = "ExecucaoFinalizada";
    public static final String RESERVAS_LIBERADAS = "ReservasLiberadas";
    public static final String EXECUCAO_CANCELADA = "ExecucaoCancelada";
    public static final String DIAGNOSTICO_ENCERRADO = "DiagnosticoEncerrado";

    private Eventos() {}

    public record Item(String sku, String nome, String tipo, Integer quantidade, BigDecimal precoUnitario) {}

    public record ServicoPrecificado(Long servicoId, String nome, BigDecimal horasTecnicas, BigDecimal precoHoras,
                                     List<Item> itens, BigDecimal total) {
        static ServicoPrecificado of(ServicoDiagnosticado s) {
            return new ServicoPrecificado(s.servicoId(), s.nome(), s.horasTecnicas(), s.precoHoras(),
                    s.itens().stream().map(i -> new Item(i.sku(), i.nome(), i.tipo().name(), i.quantidade(), i.precoUnitario())).toList(),
                    s.total());
        }
    }

    public record DiagnosticoConcluido(List<ServicoPrecificado> servicos, BigDecimal precoHora, BigDecimal total) {}

    public record Reservado(String sku, Integer quantidade) {}

    public record Faltante(String sku, String nome, Integer necessario, Integer disponivel, Integer comprar) {}

    public static DiagnosticoConcluido diagnosticoConcluido(Execucao e, BigDecimal precoHora) {
        return new DiagnosticoConcluido(e.getServicos().stream().map(ServicoPrecificado::of).toList(), precoHora, e.total());
    }

    public static Map<String, Object> itensReservados(Execucao e) {
        List<Reservado> itens = e.itensAprovados().entrySet().stream()
                .map(i -> new Reservado(i.getKey().substring(i.getKey().indexOf('#') + 1), i.getValue())).toList();
        return Map.of("servicos", e.getAprovados(), "itens", itens);
    }

    public static Map<String, Object> aquisicaoNecessaria(Execucao e) {
        return Map.of("faltantes", e.getFaltantes().stream().map(Eventos::faltante).toList());
    }

    public static Faltante faltante(ItemFaltante f) {
        return new Faltante(f.sku(), f.nome(), f.necessario(), f.disponivel(), f.comprar());
    }
}
