package com.grupo52.execution.integracao;

import com.grupo52.execution.config.SeedCatalogo;
import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.Veiculo;
import com.grupo52.execution.gateway.ExecucaoGateway;
import com.grupo52.execution.gateway.MensagemGateway;
import com.grupo52.execution.gateway.MensagemGateway.Pendente;
import com.grupo52.execution.gateway.Transacao;
import com.grupo52.execution.messaging.Envelope;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxIntegracaoTest extends IntegracaoBase {

    @Autowired
    private MensagemGateway mensagens;

    @Autowired
    private ExecucaoGateway execucoes;

    @Autowired
    private SeedCatalogo seed;

    private Pendente pendente(String id) {
        return mensagens.pendentes(1000).stream().filter(p -> p.id().equals(id)).findFirst().orElse(null);
    }

    @Test
    void pendenteEnviadaEFalha() {
        UUID id = UUID.randomUUID();
        new Transacao().add("saida", mensagens.enviar("os", new Envelope<>(id, "Teste", "s", 1L, "c",
                Instant.now(), Envelope.PRODUCER, Map.of()))).executar(dynamo);

        Pendente p = pendente(id.toString());
        assertThat(p).isNotNull();
        assertThat(p.destino()).isEqualTo("os");
        assertThat(p.correlationId()).isEqualTo("c");
        assertThat(p.corpo()).contains("\"type\":\"Teste\"");

        // a segunda réplica não consegue pegar a mesma
        assertThat(mensagens.pegar(p, Duration.ofSeconds(60))).isTrue();
        assertThat(mensagens.pegar(p, Duration.ofSeconds(60))).isFalse();
        assertThat(pendente(id.toString())).isNull();

        mensagens.falhou(p, "x".repeat(2000));
        mensagens.enviada(p);
        var item = dynamo.getItem(r -> r.tableName(tabelas.mensagens())
                .key(Map.of("pk", software.amazon.awssdk.services.dynamodb.model.AttributeValue.fromS("MSG#" + id)))).item();
        assertThat(item).containsKeys("enviadoEm", "expiraEm").doesNotContainKeys("gsi1pk", "ultimoErro");
        assertThat(item.get("tentativas").n()).isEqualTo("1");
    }

    @Test
    void gravacaoConcorrenteDaExecucaoFalha() {
        long osId = proximo();
        Execucao nova = Execucao.nova(osId, "s", "c", new Veiculo("ABC1D23", 1L, "Corolla", 2020), null, Instant.now());
        new Transacao().add("execucao", execucoes.salvar(nova)).executar(dynamo);
        assertThatThrownBy(() -> new Transacao().add("execucao", execucoes.salvar(nova)).executar(dynamo))
                .isInstanceOfSatisfying(Transacao.FalhaDeCondicao.class, f -> assertThat(f.falhou("execucao")).isTrue());

        Execucao a = execucoes.buscar(osId).orElseThrow();
        Execucao b = execucoes.buscar(osId).orElseThrow();
        new Transacao().add("execucao", execucoes.salvar(a)).executar(dynamo);
        assertThatThrownBy(() -> new Transacao().add("execucao", execucoes.salvar(b)).executar(dynamo))
                .isInstanceOf(Transacao.FalhaDeCondicao.class);
        assertThat(execucoes.buscar(osId).orElseThrow().getVersao()).isEqualTo(2);
        assertThat(new Transacao().vazia()).isTrue();
        new Transacao().executar(dynamo);
    }

    @Test
    void seedRodaDeNovoSemDuplicar() throws Exception {
        int antes = catalogo.listarServicos(null).size();
        seed.run(null);
        assertThat(catalogo.listarServicos(null)).hasSize(antes);
        assertThat(catalogoGateway.buscarPorSku("FILTRO_OLEO_001")).isPresent();
        assertThat(catalogoGateway.buscarPorSku("OLEO_MOTOR_5W30")).isPresent();
        assertThat(catalogoGateway.buscarPorSku("NADA")).isEmpty();
    }

    @Test
    void segredoEOMesmoParaTodos() {
        String primeiro = catalogoGateway.segredo("aa");
        assertThat(catalogoGateway.segredo("bb")).isEqualTo(primeiro);
    }
}
