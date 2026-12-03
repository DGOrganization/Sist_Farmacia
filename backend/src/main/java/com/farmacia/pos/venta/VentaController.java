package com.farmacia.pos.venta;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.farmacia.pos.config.AppProperties;
import com.farmacia.pos.seguridad.ContextoSucursal;
import com.farmacia.pos.venta.VentaDtos.AnularVentaRequest;
import com.farmacia.pos.venta.VentaDtos.DevolucionRequest;
import com.farmacia.pos.venta.VentaDtos.ParametrosVenta;
import com.farmacia.pos.venta.VentaDtos.RegistrarVentaRequest;
import com.farmacia.pos.venta.VentaDtos.Venta;
import com.farmacia.pos.venta.VentaDtos.VentaResumen;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/ventas")
public class VentaController {

    private final VentaService ventas;
    private final DevolucionService devoluciones;
    private final AppProperties props;

    public VentaController(VentaService ventas, DevolucionService devoluciones, AppProperties props) {
        this.ventas = ventas;
        this.devoluciones = devoluciones;
        this.props = props;
    }

    /** Parámetros de negocio que el POS necesita conocer (descuento máximo, plazo de devolución). */
    @GetMapping("/parametros")
    public ParametrosVenta parametros() {
        return devoluciones.parametros();
    }

    /**
     * Devolución parcial o total (ADMIN/ENCARGADO). El producto apto vuelve a su lote; el no apto queda
     * como merma. Reembolso en efectivo: egreso automático en el turno abierto de quien devuelve.
     */
    @PostMapping("/{id}/devoluciones")
    @ResponseStatus(HttpStatus.CREATED)
    public Venta devolver(ContextoSucursal ctx, @PathVariable long id, @Valid @RequestBody DevolucionRequest req) {
        return devoluciones.devolver(ctx, id, req);
    }

    /** Registra una venta de forma atómica. Reintentos con la misma claveIdempotencia devuelven la misma venta. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Venta registrar(ContextoSucursal ctx, @Valid @RequestBody RegistrarVentaRequest req) {
        return ventas.registrar(ctx, req);
    }

    @GetMapping("/{id}")
    public Venta obtener(ContextoSucursal ctx, @PathVariable long id) {
        return ventas.obtener(ctx, id);
    }

    @GetMapping
    public List<VentaResumen> listar(ContextoSucursal ctx,
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                                     @RequestParam(required = false) Long turnoId) {
        LocalDate dia = fecha != null ? fecha : LocalDate.now(props.zona());
        return ventas.listar(ctx, dia, turnoId, props.zonaHoraria());
    }

    @PostMapping("/{id}/anular")
    public Venta anular(ContextoSucursal ctx, @PathVariable long id, @Valid @RequestBody AnularVentaRequest req) {
        return ventas.anular(ctx, id, req.motivo());
    }
}
