package com.grupo52.execution.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// 13 dígitos com o verificador certo (pesos 1 e 3)
public class EanValidator implements ConstraintValidator<Ean, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) return true;
        if (!value.matches("\\d{13}")) return false;
        int soma = 0;
        for (int i = 0; i < 12; i++) soma += (value.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        return (10 - soma % 10) % 10 == value.charAt(12) - '0';
    }
}
