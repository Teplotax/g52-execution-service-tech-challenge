package com.grupo52.execution.usecase;

import com.grupo52.execution.domain.Execucao;
import com.grupo52.execution.domain.ItemFaltante;
import com.grupo52.execution.gateway.CatalogoGateway;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TokenAquisicaoTest {

    private static final Instant AGORA = Instant.parse("2026-12-07T10:00:00Z");

    private final CatalogoGateway catalogo = mock(CatalogoGateway.class);

    private TokenAquisicao token(Instant agora) {
        when(catalogo.segredo(anyString())).thenReturn("00112233445566778899aabbccddeeff");
        return new TokenAquisicao(catalogo, Clock.fixed(agora, ZoneOffset.UTC), 120);
    }

    @Test
    void validaOsEValidade() {
        String t = token(AGORA).gerar(7L);
        assertThat(token(AGORA).valido(7L, t)).isTrue();
        assertThat(token(AGORA).valido(8L, t)).isFalse();
        assertThat(token(AGORA.plus(Duration.ofHours(121))).valido(7L, t)).isFalse();
        assertThat(token(AGORA).valido(7L, "%%%")).isFalse();
        assertThat(token(AGORA).valido(7L, b64("7:9999999999"))).isFalse();
        assertThat(token(AGORA).valido(7L, b64("7:9999999999:assinatura"))).isFalse();
        assertThat(token(AGORA).valido(7L, b64("7:abc:x"))).isFalse();
        // segredo lido uma vez só
        TokenAquisicao mesmo = token(AGORA);
        mesmo.gerar(1L);
        mesmo.gerar(2L);
        verify(catalogo, times(4)).segredo(anyString());
    }

    private static String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @SuppressWarnings("unchecked")
    void notificadorMandaEmailQuandoTemSmtp() {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender, sender, null);
        AquisicaoNotificador n = new AquisicaoNotificador(provider, token(AGORA), "https://api/dev", "a@x.com", "b@x.com");
        Execucao e = Execucao.builder().osId(3L).faltantes(List.of(new ItemFaltante("SKU", "Disco <aro 14>", 2, 0))).build();

        assertThat(n.link(3L)).startsWith("https://api/dev/aquisicao/3?token=");
        n.notificar(e);
        verify(sender).send(any(MimeMessage.class));

        doThrow(new MailSendException("smtp fora")).when(sender).send(any(MimeMessage.class));
        n.notificar(e);
        n.notificar(e);
        verify(sender, times(2)).send(any(MimeMessage.class));

        assertThat(AquisicaoNotificador.html(e, "https://x/?a=1&b=2"))
                .contains("Disco &lt;aro 14&gt;").contains("a=1&amp;b=2").contains("<td>2</td>");
    }
}
