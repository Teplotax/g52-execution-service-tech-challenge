package com.grupo52.execution.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Constraint(validatedBy = SafeDtoValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface SafeDto {
    String message() default "O campo contém caracteres não permitidos";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
