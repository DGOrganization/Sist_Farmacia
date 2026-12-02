package com.farmacia.pos.sucursal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.seguridad.AccesoSucursalService;
import com.farmacia.pos.seguridad.UsuarioActual;

@RestController
@RequestMapping("/api/sucursales")
public class SucursalController {

    private final AccesoSucursalService acceso;

    public SucursalController(AccesoSucursalService acceso) {
        this.acceso = acceso;
    }

    /** Sucursales en las que el usuario autenticado puede operar. */
    @GetMapping
    public List<Sucursal> misSucursales() {
        UsuarioActual u = UsuarioActual.desdeContexto();
        return acceso.sucursalesPermitidas(u.id(), u.rol());
    }
}
