package com.grupo52.execution.usecase;

import com.grupo52.execution.domain.ItemDiagnosticado;
import com.grupo52.execution.domain.Produto;
import com.grupo52.execution.domain.Servico;
import com.grupo52.execution.domain.ServicoDiagnosticado;
import com.grupo52.execution.domain.Veiculo;
import com.grupo52.execution.domain.enums.TipoInsumo;
import com.grupo52.execution.domain.enums.TipoItem;
import com.grupo52.execution.exception.RegraException;
import com.grupo52.execution.gateway.CatalogoGateway;
import com.grupo52.execution.gateway.CatalogoGateway.Aplicavel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

// monta o diagnóstico: para cada tipo de peça ou insumo do serviço, escolhe o item que serve no
// modelo e ano do veículo, preferindo o que tem saldo (mesma regra da fase 3)
@Component
public class DiagnosticoUseCase {

    private final CatalogoGateway catalogo;
    private final BigDecimal precoHora;

    public DiagnosticoUseCase(CatalogoGateway catalogo, @Value("${app.preco-hora:70.00}") BigDecimal precoHora) {
        this.catalogo = catalogo;
        this.precoHora = precoHora;
    }

    public BigDecimal precoHora() {
        return precoHora;
    }

    public List<ServicoDiagnosticado> diagnosticar(List<Long> servicoIds, Veiculo veiculo) {
        List<ServicoDiagnosticado> resultado = new ArrayList<>();
        for (Long id : servicoIds.stream().distinct().toList()) {
            Servico servico = catalogo.buscarServico(id)
                    .orElseThrow(() -> new RegraException("Serviço " + id + " não encontrado"));
            List<ItemDiagnosticado> itens = new ArrayList<>();
            for (Servico.PecaNecessaria peca : servico.pecas()) {
                itens.add(escolher(TipoItem.PECA, peca.tipoPeca().name(), peca.quantidade(), veiculo));
            }
            for (TipoInsumo insumo : servico.insumos()) {
                itens.add(escolher(TipoItem.INSUMO, insumo.name(), null, veiculo));
            }
            BigDecimal horas = precoHora.multiply(servico.horasTecnicas()).setScale(2, RoundingMode.HALF_UP);
            resultado.add(new ServicoDiagnosticado(servico.id(), servico.nome(), servico.horasTecnicas(), horas, itens));
        }
        return resultado;
    }

    // peça usa a quantidade do serviço; insumo usa a da aplicação (ex.: litros de óleo do modelo)
    private ItemDiagnosticado escolher(TipoItem tipo, String categoria, Integer quantidadeFixa, Veiculo veiculo) {
        List<Aplicavel> aplicaveis = catalogo.aplicaveis(veiculo.modeloId(), tipo, categoria).stream()
                .filter(a -> a.aplicacao().atende(veiculo.modeloId(), veiculo.ano()))
                .sorted(Comparator.comparing(Aplicavel::chaveProduto))
                .toList();
        if (aplicaveis.isEmpty()) {
            throw new RegraException("Nenhum item do tipo " + categoria + " cadastrado para o " + veiculo.modelo()
                    + " " + veiculo.ano());
        }
        Map<String, Produto> produtos = catalogo.buscarProdutos(aplicaveis.stream().map(Aplicavel::chaveProduto).toList());

        Aplicavel escolhido = null;
        Aplicavel maiorSaldo = null;
        for (Aplicavel a : aplicaveis) {
            Produto p = produtos.get(a.chaveProduto());
            if (p == null) continue;
            int quantidade = quantidadeFixa != null ? quantidadeFixa : a.aplicacao().quantidade();
            if (escolhido == null && p.disponivel() >= quantidade) escolhido = a;
            if (maiorSaldo == null || p.disponivel() > produtos.get(maiorSaldo.chaveProduto()).disponivel()) maiorSaldo = a;
        }
        if (maiorSaldo == null) {
            throw new RegraException("Nenhum item do tipo " + categoria + " cadastrado para o " + veiculo.modelo()
                    + " " + veiculo.ano());
        }
        Aplicavel a = escolhido != null ? escolhido : maiorSaldo;
        Produto p = produtos.get(a.chaveProduto());
        int quantidade = quantidadeFixa != null ? quantidadeFixa : a.aplicacao().quantidade();
        return new ItemDiagnosticado(p.getSku(), p.getNome(), tipo, quantidade, p.getPreco());
    }
}
