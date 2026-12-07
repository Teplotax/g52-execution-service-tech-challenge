package com.grupo52.execution.usecase;

import com.grupo52.execution.gateway.CatalogoGateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;

// link de compras sem login: osId e validade assinados com hmac. O segredo fica no dynamo,
// gerado pelo primeiro pod, para todas as réplicas validarem o mesmo token
@Component
public class TokenAquisicao {

    private static final String ALGORITMO = "HmacSHA256";

    private final CatalogoGateway catalogo;
    private final Clock clock;
    private final Duration validade;
    private volatile byte[] segredo;

    public TokenAquisicao(CatalogoGateway catalogo, Clock clock,
                          @Value("${app.aquisicao.validade-horas:120}") long validadeHoras) {
        this.catalogo = catalogo;
        this.clock = clock;
        this.validade = Duration.ofHours(validadeHoras);
    }

    public String gerar(Long osId) {
        long expira = clock.instant().plus(validade).getEpochSecond();
        String conteudo = osId + ":" + expira;
        return base64((conteudo + ":" + assinar(conteudo)).getBytes(StandardCharsets.UTF_8));
    }

    public boolean valido(Long osId, String token) {
        try {
            String[] partes = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8).split(":");
            if (partes.length != 3 || !partes[0].equals(String.valueOf(osId))) return false;
            if (clock.instant().getEpochSecond() > Long.parseLong(partes[1])) return false;
            return MessageDigest.isEqual(assinar(partes[0] + ":" + partes[1]).getBytes(StandardCharsets.UTF_8),
                    partes[2].getBytes(StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private String assinar(String conteudo) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(segredo(), ALGORITMO));
            return base64(mac.doFinal(conteudo.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("falha ao assinar o token de aquisição", e);
        }
    }

    private byte[] segredo() {
        if (segredo == null) {
            byte[] candidato = new byte[32];
            new SecureRandom().nextBytes(candidato);
            segredo = HexFormat.of().parseHex(catalogo.segredo(HexFormat.of().formatHex(candidato)));
        }
        return segredo;
    }

    private static String base64(byte[] valor) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(valor);
    }
}
