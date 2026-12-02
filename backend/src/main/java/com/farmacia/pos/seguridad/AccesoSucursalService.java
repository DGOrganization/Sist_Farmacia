package com.farmacia.pos.seguridad;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.sucursal.Sucursal;

/** Fuente de verdad sobre qué sucursales puede operar cada usuario (consulta BD, no confía en el token). */
@Service
public class AccesoSucursalService {

    private final JdbcClient jdbc;

    public AccesoSucursalService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Sucursal> sucursalesPermitidas(long usuarioId, Rol rol) {
        if (rol.esAdmin()) {
            return jdbc.sql("""
                    SELECT id, codigo, nombre, direccion, telefono FROM sucursales
                    WHERE activa ORDER BY nombre""")
                    .query(Sucursal.class).list();
        }
        return jdbc.sql("""
                SELECT s.id, s.codigo, s.nombre, s.direccion, s.telefono
                FROM sucursales s JOIN usuario_sucursal us ON us.sucursal_id = s.id
                WHERE us.usuario_id = :uid AND s.activa ORDER BY s.nombre""")
                .param("uid", usuarioId)
                .query(Sucursal.class).list();
    }

    public boolean puedeOperar(UsuarioActual usuario, long sucursalId) {
        if (usuario.rol().esAdmin()) {
            return jdbc.sql("SELECT EXISTS (SELECT 1 FROM sucursales WHERE id = :id AND activa)")
                    .param("id", sucursalId).query(Boolean.class).single();
        }
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM usuario_sucursal us JOIN sucursales s ON s.id = us.sucursal_id
                               WHERE us.usuario_id = :uid AND us.sucursal_id = :sid AND s.activa)""")
                .param("uid", usuario.id()).param("sid", sucursalId)
                .query(Boolean.class).single();
    }

    public ContextoSucursal validar(UsuarioActual usuario, long sucursalId) {
        if (!puedeOperar(usuario, sucursalId)) {
            throw NegocioException.prohibido("No tiene acceso a la sucursal indicada.");
        }
        return new ContextoSucursal(usuario, sucursalId);
    }
}
