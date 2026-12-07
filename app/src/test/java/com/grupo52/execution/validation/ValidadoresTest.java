package com.grupo52.execution.validation;

import com.grupo52.execution.dto.request.AplicacaoRequest;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class ValidadoresTest {

    record Campos(String texto, Integer numero) {}

    @Test
    void ean() {
        EanValidator v = new EanValidator();
        assertThat(v.isValid(null, null)).isTrue();
        assertThat(v.isValid("7891342010177", null)).isTrue();
        assertThat(v.isValid("7891342010178", null)).isFalse();
        assertThat(v.isValid("789134201017", null)).isFalse();
        assertThat(v.isValid("789134201017A", null)).isFalse();
    }

    @Test
    void periodoDaAplicacao() {
        assertThat(new AplicacaoRequest(1L, "x", 2010, 2012, 1).isPeriodoValido()).isTrue();
        assertThat(new AplicacaoRequest(1L, "x", 2012, 2010, 1).isPeriodoValido()).isFalse();
        assertThat(new AplicacaoRequest(1L, "x", null, 2010, 1).isPeriodoValido()).isTrue();
        assertThat(new AplicacaoRequest(1L, "x", 2010, null, 1).isPeriodoValido()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"<b>", "javascript:alert(1)", "x' or '1", "a; drop table x", "../etc", "${x}", "#{x}"})
    void textoPerigoso(String valor) {
        assertThat(SafeDtoValidator.seguro(valor)).isFalse();
    }

    @Test
    void safeDto() {
        ConstraintValidatorContext ctx = mock(ConstraintValidatorContext.class, RETURNS_DEEP_STUBS);
        SafeDtoValidator v = new SafeDtoValidator();
        assertThat(v.isValid(new Campos("Óleo 5W-30, 1L", 1), ctx)).isTrue();
        assertThat(v.isValid(new Campos(null, null), ctx)).isTrue();
        assertThat(v.isValid(new Campos("<script>", 1), ctx)).isFalse();
        verify(ctx).disableDefaultConstraintViolation();
    }
}
