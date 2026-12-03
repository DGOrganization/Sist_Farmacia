package com.farmacia.pos.seguridad;

public enum Rol {
    ADMIN,
    ENCARGADO,
    CAJERO;

    public boolean esAdmin() {
        return this == ADMIN;
    }

    /** ADMIN o ENCARGADO: pueden anular, recibir/enviar transferencias, ver reportes de sucursal. */
    public boolean esSupervisor() {
        return this == ADMIN || this == ENCARGADO;
    }
}
