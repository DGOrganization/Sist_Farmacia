package com.farmacia.pos.common;

import org.springframework.http.HttpStatus;

/** Error de regla de negocio con código estable para el frontend. */
public class NegocioException extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;

    public NegocioException(HttpStatus status, String codigo, String mensaje) {
        super(mensaje);
        this.status = status;
        this.codigo = codigo;
    }

    public static NegocioException noEncontrado(String mensaje) {
        return new NegocioException(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", mensaje);
    }

    public static NegocioException conflicto(String codigo, String mensaje) {
        return new NegocioException(HttpStatus.CONFLICT, codigo, mensaje);
    }

    public static NegocioException invalido(String codigo, String mensaje) {
        return new NegocioException(HttpStatus.UNPROCESSABLE_ENTITY, codigo, mensaje);
    }

    public static NegocioException prohibido(String mensaje) {
        return new NegocioException(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO", mensaje);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCodigo() {
        return codigo;
    }
}
