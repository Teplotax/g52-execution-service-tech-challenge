package com.grupo52.execution.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityConfigTest {

    private static Jwt token(String iss, List<String> aud) {
        return Jwt.withTokenValue("t").header("alg", "RS256")
                .issuer(iss).audience(aud).claim("roles", List.of("ADMIN"))
                .issuedAt(Instant.now().minusSeconds(10)).expiresAt(Instant.now().plusSeconds(60))
                .build();
    }

    @Test
    void rolesViramAuthorities() {
        var auth = SecurityConfig.rolesConverter().convert(token("iss", List.of("aud")));
        assertThat(auth.getAuthorities()).extracting(GrantedAuthority::getAuthority).contains("ROLE_ADMIN");
    }

    @Test
    void validaIssuerEAudience() {
        var validator = SecurityConfig.tokenValidator("g52", "api");
        assertThat(validator.validate(token("g52", List.of("api"))).hasErrors()).isFalse();
        assertThat(validator.validate(token("g52", List.of("outra"))).hasErrors()).isTrue();
        assertThat(validator.validate(token("outro", List.of("api"))).hasErrors()).isTrue();
    }

    @Test
    void criaDecoder() {
        assertThat(new SecurityConfig().jwtDecoder("http://localhost/jwks", "g52", "api")).isNotNull();
    }
}
