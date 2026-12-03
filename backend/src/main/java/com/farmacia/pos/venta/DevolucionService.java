package com.farmacia.pos.venta;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.seguridad.ContextoSucursal;
import com.farmacia.pos.venta.VentaDtos.DevolucionRequest;
import com.farmacia.pos.venta.VentaDtos.ItemDevolucion;
import com.farmacia.pos.venta.VentaDtos.MetodoPago;
import com.farmacia.pos.venta.VentaDtos.ParametrosVenta;
import com.farmacia.pos.venta.VentaDtos.Venta;

/**
 * Devoluciones parciales o totales de una venta completada, en una sola transacción:
 * bloqueo de la venta → validación de cantidades devolvibles por línea → reparto entre las filas
 * (lotes) del detalle → reintegro al lote de origen o registro como merma → reembolso
 * (en efectivo genera un egreso trazable en el turno abierto de quien devuelve) → auditoría.
 *
 * El monto devuelto se prorratea sobre el total cobrado de cada fila (precio histórico con
 * descuento e IVA incluidos); al devolver lo último de una fila se toma el residuo exacto,
 * de modo que una devolución total reintegra exactamente lo cobrado.
 */
@Service
public class DevolucionService {

    private final JdbcClient jdbc;
    private final VentaService ventas;
    private final AuditoriaService auditoria;
    private final int diasDevolucion;
    private final BigDecimal descuentoMaxPct;

    public DevolucionService(JdbcClient jdbc, VentaService ventas, AuditoriaService auditoria,
                             @Value("${app.ventas.dias-devolucion:30}") int diasDevolucion,
                             @Value("${app.ventas.descuento-max-pct:15}") BigDecimal descuentoMaxPct) {
        this.jdbc = jdbc;
        this.ventas = ventas;
        this.auditoria = auditoria;
        this.diasDevolucion = diasDevolucion;
        this.descuentoMaxPct = descuentoMaxPct;
    }

    public ParametrosVenta parametros() {
        return new ParametrosVenta(descuentoMaxPct, diasDevolucion);
    }

    private record FilaDetalle(long id, long productoId, Long loteId, int cantidad, BigDecimal total,
                               BigDecimal impuesto, BigDecimal costoUnitario, int devuelto,
                               BigDecimal totalDevuelto, BigDecimal impuestoDevuelto) {
        int disponible() {
            return cantidad - devuelto;
        }
    }

    @Transactional
    public Venta devolver(ContextoSucursal ctx, long ventaId, DevolucionRequest req) {
        if (!ctx.rol().esSupervisor()) {
            throw NegocioException.prohibido("Solo un encargado o administrador puede registrar devoluciones.");
        }

        // 1) Venta de esta sucursal, completada y dentro del plazo. FOR UPDATE serializa devoluciones simultáneas.
        record Cab(String numero, String estado, OffsetDateTime creadoEn) {
        }
        Cab venta = jdbc.sql("SELECT numero, estado, creado_en FROM ventas WHERE id = :id AND sucursal_id = :s FOR UPDATE")
                .param("id", ventaId).param("s", ctx.sucursalId())
                .query(Cab.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Venta no encontrada en esta sucursal."));
        if (!"COMPLETADA".equals(venta.estado())) {
            throw NegocioException.conflicto("VENTA_ANULADA", "No se puede devolver una venta anulada.");
        }
        if (ChronoUnit.DAYS.between(venta.creadoEn(), OffsetDateTime.now()) > diasDevolucion) {
            throw NegocioException.conflicto("PLAZO_VENCIDO",
                    "La venta supera el plazo de devolución de " + diasDevolucion + " días.");
        }

        // 2) Filas del detalle con lo ya devuelto por cada una.
        List<FilaDetalle> filas = jdbc.sql("""
                SELECT d.id, d.producto_id, d.lote_id, d.cantidad, d.total, d.impuesto, d.costo_unitario,
                       COALESCE(SUM(dd.cantidad), 0) AS devuelto,
                       COALESCE(SUM(dd.total), 0) AS total_devuelto,
                       COALESCE(SUM(dd.impuesto), 0) AS impuesto_devuelto
                FROM detalle_venta d
                LEFT JOIN detalle_devolucion dd ON dd.detalle_venta_id = d.id
                WHERE d.venta_id = :v
                GROUP BY d.id ORDER BY d.producto_id, d.id""")
                .param("v", ventaId).query(FilaDetalle.class).list();

        Map<Long, ItemDevolucion> items = new TreeMap<>();
        for (ItemDevolucion it : req.items()) {
            items.merge(it.productoId(), it, (a, b) -> {
                if (a.reintegrar() != b.reintegrar()) {
                    throw NegocioException.invalido("ITEM_DUPLICADO",
                            "Indique un solo estado (apto / merma) por producto en cada devolución.");
                }
                return new ItemDevolucion(a.productoId(), a.cantidad() + b.cantidad(), a.reintegrar());
            });
        }

        // 3) Reparto de cada ítem entre las filas del detalle (lotes) con saldo devolvible.
        record Pieza(FilaDetalle fila, int cantidad, BigDecimal total, BigDecimal impuesto, boolean reintegrar) {
        }
        List<Pieza> piezas = new ArrayList<>();
        for (ItemDevolucion it : items.values()) {
            List<FilaDetalle> delProducto = filas.stream().filter(f -> f.productoId() == it.productoId()).toList();
            int disponible = delProducto.stream().mapToInt(FilaDetalle::disponible).sum();
            if (delProducto.isEmpty()) {
                throw NegocioException.invalido("PRODUCTO_NO_VENDIDO", "El producto " + it.productoId() + " no está en la venta.");
            }
            if (it.cantidad() > disponible) {
                throw NegocioException.conflicto("CANTIDAD_EXCEDIDA",
                        "Solo quedan " + disponible + " unidades devolvibles del producto " + it.productoId() + ".");
            }
            int pendiente = it.cantidad();
            for (FilaDetalle f : delProducto) {
                if (pendiente == 0) {
                    break;
                }
                int toma = Math.min(pendiente, f.disponible());
                if (toma == 0) {
                    continue;
                }
                BigDecimal total;
                BigDecimal imp;
                if (toma == f.disponible()) {
                    // Última porción de la fila: residuo exacto.
                    total = f.total().subtract(f.totalDevuelto());
                    imp = f.impuesto().subtract(f.impuestoDevuelto());
                } else {
                    BigDecimal fraccion = BigDecimal.valueOf(toma).divide(BigDecimal.valueOf(f.cantidad()), 10, RoundingMode.HALF_UP);
                    total = f.total().multiply(fraccion).setScale(2, RoundingMode.HALF_UP);
                    imp = f.impuesto().multiply(fraccion).setScale(2, RoundingMode.HALF_UP);
                }
                piezas.add(new Pieza(f, toma, total, imp, it.reintegrar()));
                pendiente -= toma;
            }
        }
        BigDecimal total = piezas.stream().map(Pieza::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal impuesto = piezas.stream().map(Pieza::impuesto).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.signum() <= 0) {
            throw NegocioException.invalido("DEVOLUCION_VACIA", "El monto a devolver debe ser mayor que cero.");
        }

        // 4) Reembolso en efectivo: sale de la gaveta del turno abierto de quien devuelve.
        Long turnoId = null;
        if (req.metodoReembolso() == MetodoPago.EFECTIVO) {
            turnoId = jdbc.sql("""
                    SELECT id FROM cajas_turnos WHERE usuario_id = :u AND sucursal_id = :s AND estado = 'ABIERTO'
                    FOR UPDATE""")
                    .param("u", ctx.usuarioId()).param("s", ctx.sucursalId())
                    .query(Long.class).optional()
                    .orElseThrow(() -> NegocioException.conflicto("TURNO_REQUERIDO",
                            "Para reembolsar en efectivo debe tener un turno de caja abierto en esta sucursal."));
            BigDecimal disponible = efectivoEnCaja(turnoId);
            if (total.compareTo(disponible) > 0) {
                throw NegocioException.invalido("EFECTIVO_INSUFICIENTE",
                        "No hay efectivo suficiente en caja (" + disponible + ") para reembolsar " + total + ".");
            }
        }

        String numero = siguienteNumero(ctx.sucursalId());
        long devId = jdbc.sql("""
                INSERT INTO devoluciones (venta_id, sucursal_id, turno_id, usuario_id, numero, motivo, metodo_reembolso,
                    referencia, total, impuesto)
                VALUES (:v, :s, :t, :u, :num, :motivo, :metodo, :ref, :total, :imp) RETURNING id""")
                .param("v", ventaId).param("s", ctx.sucursalId()).param("t", turnoId).param("u", ctx.usuarioId())
                .param("num", numero).param("motivo", req.motivo().trim()).param("metodo", req.metodoReembolso().name())
                .param("ref", req.referencia() == null || req.referencia().isBlank() ? null : req.referencia().trim())
                .param("total", total).param("imp", impuesto)
                .query(Long.class).single();

        // 5) Detalle y reintegro al inventario (bloqueo ordenado por producto, como en ventas).
        List<Long> aReintegrar = piezas.stream().filter(Pieza::reintegrar).map(p -> p.fila().productoId()).distinct().sorted().toList();
        if (!aReintegrar.isEmpty()) {
            jdbc.sql("""
                    SELECT id FROM inventario_sucursal WHERE sucursal_id = :s AND producto_id IN (:ids)
                    ORDER BY producto_id FOR UPDATE""")
                    .param("s", ctx.sucursalId()).param("ids", aReintegrar).query(Long.class).list();
        }
        for (Pieza p : piezas) {
            boolean reintegra = p.reintegrar() && p.fila().loteId() != null;
            jdbc.sql("""
                    INSERT INTO detalle_devolucion (devolucion_id, detalle_venta_id, producto_id, lote_id, cantidad, total,
                        impuesto, costo_unitario, reintegrado)
                    VALUES (:d, :dv, :p, :l, :c, :total, :imp, :costo, :re)""")
                    .param("d", devId).param("dv", p.fila().id()).param("p", p.fila().productoId())
                    .param("l", p.fila().loteId()).param("c", p.cantidad()).param("total", p.total())
                    .param("imp", p.impuesto()).param("costo", p.fila().costoUnitario()).param("re", reintegra)
                    .update();
            if (reintegra) {
                jdbc.sql("UPDATE lotes SET cantidad = cantidad + :c WHERE id = :id")
                        .param("c", p.cantidad()).param("id", p.fila().loteId()).update();
                jdbc.sql("""
                        UPDATE inventario_sucursal SET existencia = existencia + :c, actualizado_en = now()
                        WHERE sucursal_id = :s AND producto_id = :p""")
                        .param("c", p.cantidad()).param("s", ctx.sucursalId()).param("p", p.fila().productoId()).update();
            }
        }

        if (turnoId != null) {
            jdbc.sql("""
                    INSERT INTO movimientos_caja (turno_id, tipo, monto, motivo, usuario_id, devolucion_id)
                    VALUES (:t, 'EGRESO', :monto, :motivo, :u, :d)""")
                    .param("t", turnoId).param("monto", total)
                    .param("motivo", "Devolución " + numero + " de venta " + venta.numero())
                    .param("u", ctx.usuarioId()).param("d", devId).update();
        }

        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "DEVOLUCION_REGISTRADA",
                "devolucion", devId, Map.of("venta", venta.numero(), "numero", numero, "total", total,
                        "metodo", req.metodoReembolso().name()));
        return ventas.obtener(ctx, ventaId);
    }

    /** Fondo + efectivo de ventas completadas + ingresos − egresos del turno. */
    private BigDecimal efectivoEnCaja(long turnoId) {
        return jdbc.sql("""
                SELECT t.monto_apertura
                     + COALESCE((SELECT SUM(p.monto) FROM pagos_venta p JOIN ventas v ON v.id = p.venta_id
                                 WHERE v.turno_id = t.id AND v.estado = 'COMPLETADA' AND p.metodo = 'EFECTIVO'), 0)
                     + COALESCE((SELECT SUM(m.monto) FROM movimientos_caja m WHERE m.turno_id = t.id AND m.tipo = 'INGRESO'), 0)
                     - COALESCE((SELECT SUM(m.monto) FROM movimientos_caja m WHERE m.turno_id = t.id AND m.tipo = 'EGRESO'), 0)
                FROM cajas_turnos t WHERE t.id = :t""")
                .param("t", turnoId).query(BigDecimal.class).single();
    }

    private String siguienteNumero(long sucursalId) {
        jdbc.sql("INSERT INTO correlativos (sucursal_id, tipo_documento) VALUES (:s, 'DEVOLUCION') ON CONFLICT DO NOTHING")
                .param("s", sucursalId).update();
        long n = jdbc.sql("""
                UPDATE correlativos SET siguiente = siguiente + 1
                WHERE sucursal_id = :s AND tipo_documento = 'DEVOLUCION' RETURNING siguiente - 1""")
                .param("s", sucursalId).query(Long.class).single();
        String codigo = jdbc.sql("SELECT codigo FROM sucursales WHERE id = :s").param("s", sucursalId)
                .query(String.class).single();
        return "%s-D-%08d".formatted(codigo, n);
    }
}
