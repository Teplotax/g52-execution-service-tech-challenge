package com.grupo52.execution.controller;

import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.ItemFaltante;
import com.grupo52.execution.domain.enums.StatusExecucao;
import com.grupo52.execution.exception.NaoEncontradoException;
import com.grupo52.execution.exception.RegraException;
import com.grupo52.execution.usecase.ExecucaoUseCase;
import com.grupo52.execution.usecase.TokenAquisicao;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.HtmlUtils;

// página aberta pelo link do e-mail de compras; sem login, vale o token
@RestController
@RequestMapping(value = "/aquisicao", produces = MediaType.TEXT_HTML_VALUE)
@RequiredArgsConstructor
public class AquisicaoController {

    private final ExecucaoUseCase useCase;
    private final TokenAquisicao token;

    @GetMapping("/{osId}")
    public ResponseEntity<String> pagina(@PathVariable Long osId, @RequestParam(defaultValue = "") String token) {
        if (!this.token.valido(osId, token)) return pagina(HttpStatus.FORBIDDEN, "Link inválido ou expirado.");
        Execucao e;
        try {
            e = useCase.buscar(osId);
        } catch (NaoEncontradoException ex) {
            return pagina(HttpStatus.NOT_FOUND, "Ordem de serviço não encontrada.");
        }
        if (e.getStatus() != StatusExecucao.AGUARDANDO_AQUISICAO) {
            return pagina(HttpStatus.CONFLICT, "Não há aquisição pendente para a OS #" + osId + ".");
        }
        StringBuilder sb = new StringBuilder("<h2>Aquisição da OS #").append(osId).append("</h2><table border=\"1\" cellpadding=\"6\">")
                .append("<tr><th>Item</th><th>Necessário</th><th>Disponível</th><th>Comprar</th></tr>");
        for (ItemFaltante f : e.getFaltantes()) {
            sb.append("<tr><td>").append(HtmlUtils.htmlEscape(f.nome())).append("</td><td>").append(f.necessario())
                    .append("</td><td>").append(f.disponivel()).append("</td><td>").append(f.comprar()).append("</td></tr>");
        }
        // relativo para manter o prefixo do stage do api gateway
        String acao = "?token=" + HtmlUtils.htmlEscape(token);
        sb.append("</table><form method=\"post\" action=\"").append(acao).append("&amp;decisao=confirmar\">")
                .append("<button>Confirmar compra e entrada no estoque</button></form>")
                .append("<form method=\"post\" action=\"").append(acao).append("&amp;decisao=recusar\">")
                .append("<button>Recusar</button></form>");
        return pagina(HttpStatus.OK, sb.toString());
    }

    @PostMapping("/{osId}")
    public ResponseEntity<String> decidir(@PathVariable Long osId, @RequestParam(defaultValue = "") String token,
                                          @RequestParam(defaultValue = "confirmar") String decisao) {
        if (!this.token.valido(osId, token)) return pagina(HttpStatus.FORBIDDEN, "Link inválido ou expirado.");
        try {
            if ("recusar".equals(decisao)) {
                useCase.recusarAquisicao(osId);
                return pagina(HttpStatus.OK, "Aquisição da OS #" + osId + " recusada.");
            }
            useCase.confirmarAquisicao(osId);
            return pagina(HttpStatus.OK, "Aquisição da OS #" + osId + " confirmada. Os itens entraram no estoque e estão reservados.");
        } catch (NaoEncontradoException e) {
            return pagina(HttpStatus.NOT_FOUND, "Ordem de serviço não encontrada.");
        } catch (RegraException e) {
            return pagina(HttpStatus.CONFLICT, HtmlUtils.htmlEscape(e.getMessage()));
        }
    }

    private static ResponseEntity<String> pagina(HttpStatus status, String corpo) {
        return ResponseEntity.status(status)
                .body("<html><head><meta charset=\"UTF-8\"/></head><body style=\"font-family:Arial,sans-serif\">"
                        + corpo + "</body></html>");
    }
}
