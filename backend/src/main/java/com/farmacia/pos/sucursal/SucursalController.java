package com.farmacia.pos.sucursal;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.seguridad.AccesoSucursalService;
import com.farmacia.pos.seguridad.UsuarioActual;

@RestController
@RequestMapping("/api/sucursales")
public class SucursalController {

    private final AccesoSucursalService acceso;
    private final JdbcClient jdbc;

    public SucursalController(AccesoSucursalService acceso, JdbcClient jdbc) {
        this.acceso = acceso;
        this.jdbc = jdbc;
    }

    /** Sucursales en las que el usuario autenticado puede operar. */
    @GetMapping
    public List<Sucursal> misSucursales() {
        UsuarioActual u = UsuarioActual.desdeContexto();
        return acceso.sucursalesPermitidas(u.id(), u.rol());
    }

    /** Directorio de sucursales activas (para elegir origen/destino de transferencias). */
    @GetMapping("/directorio")
    public List<Sucursal> directorio() {
        return jdbc.sql("SELECT id, codigo, nombre, direccion, telefono FROM sucursales WHERE activa ORDER BY nombre")
                .query(Sucursal.class).list();
    }
}
