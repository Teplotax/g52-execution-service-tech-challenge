package com.grupo52.execution.handler;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void erroInesperadoViraInterno() {
        assertThat(handler.inesperado(new IllegalStateException("x")).getStatusCode().value()).isEqualTo(500);
    }

    @Test
    void restricao() {
        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> v = mock(ConstraintViolation.class);
        when(v.getMessage()).thenReturn("inválido");
        assertThat(handler.restricao(new ConstraintViolationException(Set.of(v))).getBody().messages()).containsExactly("inválido");
    }

    @Test
    void parametroInvalido() {
        HandlerMethodValidationException e = mock(HandlerMethodValidationException.class);
        doReturn(List.of(new DefaultMessageSourceResolvable(null, null, "ean ruim"))).when(e).getAllErrors();
        assertThat(handler.parametroInvalido(e).getBody().messages()).containsExactly("ean ruim");
    }

    @Test
    void tipoSemClasseConhecida() {
        var e = new MethodArgumentTypeMismatchException("x", null, "id", null, null);
        assertThat(handler.tipoInvalido(e).getBody().message()).contains("desconhecido");
    }
}
