package com.grupo52.execution.config;

import com.grupo52.execution.DynamoLocal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.security.enabled=true", "app.security.jwt.jwk-set-uri=http://localhost/jwks",
        "app.seed.carregar=false"})
@AutoConfigureMockMvc
@Import(DynamoLocal.class)
class SegurancaTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void soAdminAcessaCatalogoEFila() throws Exception {
        mvc.perform(get("/pecas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/execucoes").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENTE"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/servicos").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void infoHealthELinkDeComprasSaoPublicos() throws Exception {
        mvc.perform(get("/execution/info")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        // sem token hmac válido a própria rota recusa
        mvc.perform(get("/aquisicao/1").param("token", "x")).andExpect(status().isForbidden());
    }
}
