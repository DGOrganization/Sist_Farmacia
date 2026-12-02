package com.farmacia.pos.caja;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.caja.CajaDtos.AbrirTurnoRequest;
import com.farmacia.pos.caja.CajaDtos.CajaEstado;
import com.farmacia.pos.caja.CajaDtos.CerrarTurnoRequest;
import com.farmacia.pos.caja.CajaDtos.MovimientoRequest;
import com.farmacia.pos.caja.CajaDtos.ResumenTurno;
import com.farmacia.pos.config.AppProperties;
import com.farmacia.pos.caja.CajaDtos.Turno;
import com.farmacia.pos.seguridad.ContextoSucursal;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/cajas")
public class CajaController {

    private final CajaService cajas;
    private final CierreCajaService cierre;
    private final AppProperties props;

    public CajaController(CajaService cajas, CierreCajaService cierre, AppProperties props) {
        this.cajas = cajas;
        this.cierre = cierre;
        this.props = props;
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

    /** Historial de turnos (por defecto, hoy). */
    @GetMapping("/turnos")
    public List<Turno> historial(ContextoSucursal ctx,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        LocalDate hoy = LocalDate.now(props.zona());
        return cierre.historial(ctx, desde != null ? desde : hoy, hasta != null ? hasta : hoy, props.zonaHoraria());
    }

    /** Corte X (turno abierto) o corte Z (turno cerrado). */
    @GetMapping("/turnos/{id}/resumen")
    public ResumenTurno resumen(ContextoSucursal ctx, @PathVariable long id) {
        return cierre.resumen(ctx, id);
    }

    @PostMapping("/turnos/{id}/movimientos")
    @ResponseStatus(HttpStatus.CREATED)
    public ResumenTurno movimiento(ContextoSucursal ctx, @PathVariable long id, @Valid @RequestBody MovimientoRequest req) {
        return cierre.registrarMovimiento(ctx, id, req);
    }

    @PostMapping("/turnos/{id}/cerrar")
    public ResumenTurno cerrar(ContextoSucursal ctx, @PathVariable long id, @Valid @RequestBody CerrarTurnoRequest req) {
        return cierre.cerrar(ctx, id, req);
    }
}
