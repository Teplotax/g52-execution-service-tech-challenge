package com.grupo52.execution.usecase;

import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.ItemFaltante;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Veiculo;
import com.grupo52.execution.domain.enums.StatusExecucao;
import com.grupo52.execution.dto.evento.Eventos;
import com.grupo52.execution.exception.ConflitoException;
import com.grupo52.execution.exception.NaoEncontradoException;
import com.grupo52.execution.exception.RegraException;
import com.grupo52.execution.exception.StatusInvalidoException;
import com.grupo52.execution.gateway.CatalogoGateway;
import com.grupo52.execution.gateway.ExecucaoGateway;
import com.grupo52.execution.gateway.ExecucaoGateway.Reserva;
import com.grupo52.execution.gateway.MensagemGateway;
import com.grupo52.execution.gateway.Transacao;
import com.grupo52.execution.messaging.Comando;
import com.grupo52.execution.messaging.MensagemDuplicada;
import com.grupo52.execution.messaging.Respostas;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.grupo52.execution.domain.enums.StatusExecucao.*;

// passos da saga do lado do execution: cada um grava estado, estoque, resposta e deduplicação
// numa única TransactWriteItems
@Slf4j
@Service
@RequiredArgsConstructor
public class ExecucaoUseCase {

    private final ExecucaoGateway execucoes;
    private final CatalogoGateway catalogo;
    private final MensagemGateway mensagens;
    private final Respostas respostas;
    private final DiagnosticoUseCase diagnostico;
    private final AquisicaoNotificador notificador;
    private final DynamoDbClient dynamo;
    private final Clock clock;

    // consultas

    public Execucao buscar(Long osId) {
        return execucoes.buscar(osId).orElseThrow(() -> new NaoEncontradoException("Execução não encontrada"));
    }

    public List<Execucao> listar(List<StatusExecucao> status) {
        List<Execucao> lista = new ArrayList<>();
        status.forEach(s -> lista.addAll(execucoes.listar(s)));
        return lista;
    }

    // comandos do orquestrador

    public void iniciarDiagnostico(Comando c, Veiculo veiculo, String observacoes) {
        Transacao t = transacao(c);
        Execucao e = execucoes.buscar(c.osId()).orElse(null);
        if (e == null) {
            e = Execucao.nova(c.osId(), c.sagaId(), c.correlationId(), veiculo, observacoes, agora());
            t.add("execucao", execucoes.salvar(e));
        }
        t.add("resposta", respostas.para(e, Eventos.DIAGNOSTICO_INICIADO, Map.of()));
        executar(t, c);
    }

    public void reservarItens(Comando c, List<Long> servicos) {
        Optional<Execucao> encontrada = execucoes.buscar(c.osId());
        if (encontrada.isEmpty()) {
            ignorar(c, "execução não existe");
            return;
        }
        Execucao e = encontrada.get();
        Transacao t = transacao(c);
        if (e.jaPassouDe(RESERVADA)) {
            t.add("resposta", respostas.para(e, Eventos.ITENS_RESERVADOS, Eventos.itensReservados(e)));
            executar(t, c);
            return;
        }
        if (e.getStatus() == AGUARDANDO_AQUISICAO) {
            t.add("resposta", respostas.para(e, Eventos.AQUISICAO_NECESSARIA, Eventos.aquisicaoNecessaria(e)));
            executar(t, c);
            return;
        }
        if (e.getStatus() != DIAGNOSTICADA) {
            ignorar(c, "execução em " + e.getStatus());
            return;
        }

        e.aprovar(servicos);
        Map<String, Integer> itens = e.itensAprovados();
        Map<String, Produto> produtos = catalogo.buscarProdutos(itens.keySet());
        List<ItemFaltante> faltantes = faltantes(e, itens, produtos);

        if (faltantes.isEmpty()) {
            e.reservar(agora());
            itens.forEach((chave, q) -> {
                t.add("estoque:" + chave, catalogo.reservar(chave, q));
                t.add("reserva", execucoes.reservar(e.getOsId(), chave, q));
            });
            t.add("execucao", execucoes.salvar(e));
            t.add("resposta", respostas.para(e, Eventos.ITENS_RESERVADOS, Eventos.itensReservados(e)));
            // saldo mudou entre a leitura e a gravação: a mensagem volta e é refeita com o saldo novo
            executar(t, c);
            return;
        }

        // nada é reservado enquanto faltar alguma coisa
        e.aguardarAquisicao(faltantes, agora());
        t.add("execucao", execucoes.salvar(e));
        t.add("resposta", respostas.para(e, Eventos.AQUISICAO_NECESSARIA, Eventos.aquisicaoNecessaria(e)));
        executar(t, c);
        notificador.notificar(e);
    }

    public void liberarParaExecucao(Comando c) {
        Optional<Execucao> encontrada = execucoes.buscar(c.osId());
        if (encontrada.isEmpty() || !(encontrada.get().getStatus() == RESERVADA || encontrada.get().jaPassouDe(NA_FILA))) {
            ignorar(c, encontrada.map(e -> "execução em " + e.getStatus()).orElse("execução não existe"));
            return;
        }
        Execucao e = encontrada.get();
        Transacao t = transacao(c);
        if (e.getStatus() == RESERVADA) {
            e.enfileirar(agora());
            t.add("execucao", execucoes.salvar(e));
        }
        t.add("resposta", respostas.para(e, Eventos.EXECUCAO_ENFILEIRADA, Map.of()));
        executar(t, c);
    }

    // compensações: sempre respondem, mesmo sem nada para desfazer

    public void liberarReservas(Comando c, String motivo) {
        Transacao t = transacao(c);
        for (Reserva r : execucoes.reservas(c.osId())) {
            t.add("estoque:" + r.chaveProduto(), catalogo.liberar(r.chaveProduto(), r.quantidade()));
            t.add("reserva", execucoes.removerReserva(c.osId(), r.chaveProduto()));
        }
        responderCompensacao(c, t, Eventos.RESERVAS_LIBERADAS, e -> e.liberarReservas(motivo, agora()));
    }

    public void cancelarExecucao(Comando c, String motivo) {
        responderCompensacao(c, transacao(c), Eventos.EXECUCAO_CANCELADA, e -> e.cancelar(motivo, agora()));
    }

    public void encerrarDiagnostico(Comando c, String motivo) {
        responderCompensacao(c, transacao(c), Eventos.DIAGNOSTICO_ENCERRADO, e -> e.encerrar(motivo, agora()));
    }

    private void responderCompensacao(Comando c, Transacao t, String tipo, java.util.function.Predicate<Execucao> mudanca) {
        Optional<Execucao> e = execucoes.buscar(c.osId());
        if (e.isPresent()) {
            if (mudanca.test(e.get())) t.add("execucao", execucoes.salvar(e.get()));
            t.add("resposta", respostas.para(e.get(), tipo, Map.of()));
        } else {
            t.add("resposta", respostas.para(c, tipo));
        }
        executar(t, c);
    }

    // ações do mecânico e de compras

    public Execucao diagnosticar(Long osId, List<Long> servicoIds, String observacoes) {
        Execucao e = buscar(osId);
        if (e.getStatus() != EM_DIAGNOSTICO) {
            throw new StatusInvalidoException("Não é possível registrar o diagnóstico com a execução em " + e.getStatus());
        }
        e.concluirDiagnostico(diagnostico.diagnosticar(servicoIds, e.getVeiculo()), observacoes, agora());
        Transacao t = new Transacao()
                .add("execucao", execucoes.salvar(e))
                .add("resposta", respostas.para(e, Eventos.DIAGNOSTICO_CONCLUIDO, Eventos.diagnosticoConcluido(e, diagnostico.precoHora())));
        executar(t, null);
        return buscar(osId);
    }

    // compra só o que falta, com base no saldo de agora, e reserva tudo
    public Execucao confirmarAquisicao(Long osId) {
        Execucao e = buscar(osId);
        if (e.getStatus() != AGUARDANDO_AQUISICAO) {
            throw new StatusInvalidoException("Não há aquisição pendente para esta OS (execução em " + e.getStatus() + ")");
        }
        Map<String, Integer> itens = e.itensAprovados();
        Map<String, Produto> produtos = catalogo.buscarProdutos(itens.keySet());
        Transacao t = new Transacao();
        itens.forEach((chave, q) -> {
            Produto p = produtos.get(chave);
            if (p == null) throw new RegraException("Item " + chave + " não existe mais no catálogo");
            int compra = Math.max(0, q - p.disponivel());
            t.add("estoque:" + chave, catalogo.comprarEReservar(chave, compra, q, p.disponivel()));
            t.add("reserva", execucoes.reservar(osId, chave, q));
        });
        e.reservar(agora());
        t.add("execucao", execucoes.salvar(e));
        t.add("resposta", respostas.para(e, Eventos.ITENS_RESERVADOS, Eventos.itensReservados(e)));
        executar(t, null);
        return buscar(osId);
    }

    public Execucao recusarAquisicao(Long osId) {
        Execucao e = buscar(osId);
        e.recusarAquisicao(agora());
        executar(new Transacao()
                .add("execucao", execucoes.salvar(e))
                .add("resposta", respostas.para(e, Eventos.AQUISICAO_RECUSADA, Map.of())), null);
        return buscar(osId);
    }

    public Execucao iniciar(Long osId) {
        Execucao e = buscar(osId);
        e.iniciar(agora());
        executar(new Transacao()
                .add("execucao", execucoes.salvar(e))
                .add("resposta", respostas.para(e, Eventos.EXECUCAO_INICIADA, Map.of())), null);
        return buscar(osId);
    }

    // dá baixa no que estava reservado
    public Execucao finalizar(Long osId) {
        Execucao e = buscar(osId);
        e.finalizar(agora());
        Transacao t = new Transacao();
        for (Reserva r : execucoes.reservas(osId)) {
            t.add("estoque:" + r.chaveProduto(), catalogo.baixar(r.chaveProduto(), r.quantidade()));
            t.add("reserva", execucoes.removerReserva(osId, r.chaveProduto()));
        }
        t.add("execucao", execucoes.salvar(e));
        t.add("resposta", respostas.para(e, Eventos.EXECUCAO_FINALIZADA, Map.of()));
        executar(t, null);
        return buscar(osId);
    }

    // apoio

    private List<ItemFaltante> faltantes(Execucao e, Map<String, Integer> itens, Map<String, Produto> produtos) {
        List<ItemFaltante> faltantes = new ArrayList<>();
        itens.forEach((chave, q) -> {
            Produto p = produtos.get(chave);
            int disponivel = p == null ? 0 : p.disponivel();
            if (disponivel < q) {
                String sku = chave.substring(chave.indexOf('#') + 1);
                faltantes.add(new ItemFaltante(sku, p == null ? sku : p.getNome(), q, disponivel));
            }
        });
        return faltantes;
    }

    private Transacao transacao(Comando c) {
        return new Transacao().add("dedup", mensagens.recebida(c.messageId(), c.type()));
    }

    // sem mudar nada, mas a mensagem conta como processada
    private void ignorar(Comando c, String motivo) {
        log.warn("{} da OS {} ignorado: {}", c.type(), c.osId(), motivo);
        executar(transacao(c), c);
    }

    private void executar(Transacao t, Comando c) {
        try {
            t.executar(dynamo);
        } catch (Transacao.FalhaDeCondicao f) {
            if (f.falhou("dedup") && c != null) throw new MensagemDuplicada(c.messageId());
            if (f.falhou("estoque")) throw new ConflitoException("O estoque mudou durante a operação, tente de novo");
            throw new ConflitoException("A execução foi alterada por outra operação, tente de novo");
        }
    }

    private Instant agora() {
        return clock.instant();
    }
}
