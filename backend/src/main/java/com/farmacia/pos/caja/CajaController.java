package com.farmacia.pos.caja;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.caja.CajaDtos.AbrirTurnoRequest;
import com.farmacia.pos.caja.CajaDtos.CajaEstado;
import com.farmacia.pos.caja.CajaDtos.Turno;
import com.farmacia.pos.seguridad.ContextoSucursal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/cajas")
public class CajaController {

    private final CajaService cajas;

    public CajaController(CajaService cajas) {
        this.cajas = cajas;
    }

    @GetMapping
    public List<CajaEstado> listar(ContextoSucursal ctx) {
        return cajas.cajas(ctx);
    }

    /** 200 con el turno abierto del usuario en la sucursal activa, o 204 si no tiene. */
    @GetMapping("/turno-actual")
    public ResponseEntity<Turno> turnoActual(ContextoSucursal ctx) {
        return cajas.turnoActual(ctx).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/turnos/{id}")
    public Turno turno(ContextoSucursal ctx, @PathVariable long id) {
        return cajas.turno(ctx, id);
    }

    @PostMapping("/turnos")
    @ResponseStatus(HttpStatus.CREATED)
    public Turno abrir(ContextoSucursal ctx, @Valid @RequestBody AbrirTurnoRequest req) {
        return cajas.abrir(ctx, req);
    }
}
