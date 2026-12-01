package com.estoque.exception;

/** Conflito com o estado atual, ex.: SKU duplicado (HTTP 409). */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
