package com.grupo52.execution.usecase;

import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.ItemFaltante;
import com.grupo52.execution.observability.EventosNegocio;
import com.grupo52.execution.observability.Rastreio;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

// e-mail para compras com o link de confirmação. Sem smtp configurado, o link só vai para o log
@Slf4j
@Component
public class AquisicaoNotificador {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final TokenAquisicao token;
    private final String baseUrl;
    private final String remetente;
    private final String destinatario;

    public AquisicaoNotificador(ObjectProvider<JavaMailSender> mailSender, TokenAquisicao token,
                                @Value("${app.aquisicao.base-url:}") String baseUrl,
                                @Value("${app.aquisicao.remetente:oficina@teplocar.com.br}") String remetente,
                                @Value("${app.aquisicao.destinatario:almoxarifado@teplocar.com.br}") String destinatario) {
        this.mailSender = mailSender;
        this.token = token;
        this.baseUrl = baseUrl;
        this.remetente = remetente;
        this.destinatario = destinatario;
    }

    public String link(Long osId) {
        return baseUrl + "/aquisicao/" + osId + "?token=" + token.gerar(osId);
    }

    // falha no e-mail não desfaz a aquisição: o link continua no log e o prazo da saga cobre o resto
    public void notificar(Execucao e) {
        String link = link(e.getOsId());
        log.info("aquisição necessária para a OS {}: {}", e.getOsId(), link);
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) return;
        try {
            MimeMessage mensagem = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensagem, true, "UTF-8");
            helper.setFrom(remetente);
            helper.setTo(destinatario);
            helper.setSubject("Aquisição necessária - Ordem de Serviço #" + e.getOsId());
            helper.setText(html(e, link), true);
            sender.send(mensagem);
        } catch (Exception ex) {
            log.error("falha ao enviar o e-mail de aquisição da OS {}", e.getOsId(), ex);
            Rastreio.marcar(null, null, e.getOsId());
            EventosNegocio.integracaoFalha("EMAIL", "Aquisição", ex);
        }
    }

    static String html(Execucao e, String link) {
        StringBuilder sb = new StringBuilder("<html><body style=\"font-family:Arial,sans-serif\">")
                .append("<h2>Aquisição necessária - Ordem de Serviço #").append(e.getOsId()).append("</h2>")
                .append("<p>Os itens abaixo não têm saldo para a reserva:</p>")
                .append("<table border=\"1\" cellpadding=\"6\" style=\"border-collapse:collapse\">")
                .append("<tr><th>Item</th><th>Necessário</th><th>Disponível</th><th>Comprar</th></tr>");
        for (ItemFaltante f : e.getFaltantes()) {
            sb.append("<tr><td>").append(HtmlUtils.htmlEscape(f.nome())).append(" (").append(HtmlUtils.htmlEscape(f.sku()))
                    .append(")</td><td>").append(f.necessario()).append("</td><td>").append(f.disponivel())
                    .append("</td><td>").append(f.comprar()).append("</td></tr>");
        }
        return sb.append("</table><p><a href=\"").append(HtmlUtils.htmlEscape(link))
                .append("\">Abrir a confirmação da aquisição</a></p></body></html>").toString();
    }
}
