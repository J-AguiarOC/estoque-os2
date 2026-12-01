package com.estoque.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um campo de DTO que revela custo. Ele só é serializado para os perfis de
 * {@link com.estoque.security.VisibilidadeCusto}; para os demais, some do JSON.
 * Ver {@link com.estoque.config.JacksonCustoConfig}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface Custo {
}
