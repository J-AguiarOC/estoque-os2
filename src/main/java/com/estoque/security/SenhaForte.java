package com.estoque.security;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;

/**
 * Aplica a {@link PoliticaSenha} (sem a regra do login, que é conferida no UsuarioService).
 * Falha vira 400 com a lista de regras violadas em {@code erros.<campo>}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Constraint(validatedBy = SenhaForte.Validador.class)
public @interface SenhaForte {

    String message() default "Senha fraca";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<SenhaForte, String> {
        @Override
        public boolean isValid(String senha, ConstraintValidatorContext ctx) {
            List<String> erros = PoliticaSenha.violacoes(senha, null);
            if (erros.isEmpty()) {
                return true;
            }
            ctx.disableDefaultConstraintViolation();
            ctx.buildConstraintViolationWithTemplate(PoliticaSenha.mensagem(erros)).addConstraintViolation();
            return false;
        }
    }
}
