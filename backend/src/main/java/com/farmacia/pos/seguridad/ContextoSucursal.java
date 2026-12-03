package com.farmacia.pos.seguridad;

/**
 * Contexto de operación validado: usuario autenticado + sucursal activa
 * (cabecera X-Sucursal-Id) a la que el usuario tiene acceso.
 * Se inyecta como parámetro en los controladores.
 */
public record ContextoSucursal(UsuarioActual usuario, long sucursalId) {

    public long usuarioId() {
        return usuario.id();
    }

    public Rol rol() {
        return usuario.rol();
    }
}
