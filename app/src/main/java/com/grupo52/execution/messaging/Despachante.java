package com.grupo52.execution.messaging;

import com.grupo52.execution.domain.Veiculo;
import com.grupo52.execution.usecase.ExecucaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

// lê o envelope e chama o passo certo; exceção faz a mensagem voltar para a fila
@Slf4j
@Component
@RequiredArgsConstructor
public class Despachante {

    private final ExecucaoUseCase useCase;
    private final ObjectMapper json;

    public void processar(String corpo) {
        JsonNode raiz = json.readTree(corpo);
        Comando c = new Comando(texto(raiz, "messageId"), texto(raiz, "type"), texto(raiz, "sagaId"),
                raiz.hasNonNull("osId") ? raiz.get("osId").asLong() : null, texto(raiz, "correlationId"), raiz.get("payload"));
        if (c.messageId() == null || c.type() == null || c.osId() == null) {
            log.error("mensagem sem messageId, type ou osId descartada: {}", corpo);
            return;
        }
        if (c.correlationId() != null) MDC.put("correlationId", c.correlationId());
        try {
            switch (c.type()) {
                case "IniciarDiagnostico" -> useCase.iniciarDiagnostico(c,
                        json.treeToValue(c.payload().get("veiculo"), Veiculo.class), c.texto("observacoes"));
                case "ReservarItens" -> useCase.reservarItens(c, ids(c.payload().get("servicos")));
                case "LiberarParaExecucao" -> useCase.liberarParaExecucao(c);
                case "LiberarReservas" -> useCase.liberarReservas(c, c.texto("motivo"));
                case "CancelarExecucao" -> useCase.cancelarExecucao(c, c.texto("motivo"));
                case "EncerrarDiagnostico" -> useCase.encerrarDiagnostico(c, c.texto("motivo"));
                default -> log.warn("comando desconhecido {} descartado", c.type());
            }
        } finally {
            MDC.remove("correlationId");
        }
    }

    private static List<Long> ids(JsonNode servicos) {
        List<Long> ids = new ArrayList<>();
        if (servicos != null) servicos.forEach(s -> ids.add(s.asLong()));
        return ids;
    }

    private static String texto(JsonNode raiz, String campo) {
        return raiz.hasNonNull(campo) ? raiz.get(campo).asString() : null;
    }
}
