package com.recetafacil.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Error de negocio con un código HTTP y un mensaje claro para el usuario. */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String mensaje) {
        super(mensaje);
        this.status = status;
    }
}
