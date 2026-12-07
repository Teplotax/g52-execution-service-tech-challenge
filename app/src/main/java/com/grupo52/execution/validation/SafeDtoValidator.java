package com.grupo52.execution.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.lang.reflect.RecordComponent;
import java.util.regex.Pattern;

// barra html, script, sql e template injection em qualquer campo texto do record
public class SafeDtoValidator implements ConstraintValidator<SafeDto, Record> {

    private static final Pattern BLOQUEADO = Pattern.compile(
            "(?i)<[^>]*>|javascript:|on\\w+\\s*=|'\\s*(or|and)\\s*'?\\d|--\\s"
                    + "|;\\s*(drop|delete|insert|update|select|exec|union)\\b|\\.\\./|\\.\\.\\\\"
                    + "|\\$\\{|#\\{|\\\\x[0-9a-f]{2}|\\u0000");

    public static boolean seguro(String valor) {
        return valor == null || !BLOQUEADO.matcher(valor).find();
    }

    @Override
    public boolean isValid(Record value, ConstraintValidatorContext context) {
        boolean valido = true;
        for (RecordComponent componente : value.getClass().getRecordComponents()) {
            if (!seguro(texto(value, componente))) {
                valido = false;
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate("O campo contém caracteres não permitidos")
                        .addPropertyNode(componente.getName())
                        .addConstraintViolation();
            }
        }
        return valido;
    }

    private static String texto(Record value, RecordComponent componente) {
        try {
            return componente.getAccessor().invoke(value) instanceof String s ? s : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
