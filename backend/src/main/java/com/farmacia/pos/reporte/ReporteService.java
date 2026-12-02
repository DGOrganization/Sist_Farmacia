package com.farmacia.pos.reporte;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.config.AppProperties;
import com.farmacia.pos.seguridad.ContextoSucursal;

/**
 * Reportes de ventas e inventario. Solo supervisores.
 * Alcance SUCURSAL = sucursal activa; CADENA = todas (solo ADMIN).
 * Las fechas se interpretan en la zona horaria de la aplicación.
 */
@Service
public class ReporteService {

    public enum Alcance { SUCURSAL, CADENA }

    public record Filtro(LocalDate desde, LocalDate hasta, Alcance alcance) {
    }

    public record Resumen(int ventas, int anuladas, BigDecimal totalAnulado, int unidades, BigDecimal total,
                          BigDecimal impuesto, BigDecimal descuento, BigDecimal ventaNeta, BigDecimal costo,
                          BigDecimal margenBruto, BigDecimal margenPct, BigDecimal ticketPromedio) {
    }

    public record ResumenComparado(Resumen actual, Resumen anterior, LocalDate anteriorDesde, LocalDate anteriorHasta) {
    }

    public record VentaDiaria(LocalDate fecha, int ventas, BigDecimal total) {
    }

    public record MetodoPagoTotal(String metodo, int transacciones, BigDecimal total) {
    }

    public record ProductoTop(long productoId, String sku, String nombreComercial, String presentacion, int unidades,
                              BigDecimal total, BigDecimal margen) {
    }

    public record SucursalTotal(long sucursalId, String codigo, String nombre, int ventas, BigDecimal total,
                                BigDecimal ticketPromedio, BigDecimal margenBruto) {
    }

    public record CajeroTotal(String cajero, String sucursal, int ventas, int anuladas, BigDecimal total) {
    }

    public record InventarioValorizado(long sucursalId, String codigo, String nombre, int productos, int unidades,
                                       BigDecimal valorCosto, BigDecimal valorVenta, int unidadesPorVencer,
                                       BigDecimal valorPorVencer, int unidadesVencidas, BigDecimal valorVencido) {
    }

    public record CorteCaja(long turnoId, String sucursal, String caja, String cajero, OffsetDateTime abiertoEn,
                            OffsetDateTime cerradoEn, BigDecimal efectivoEsperado, BigDecimal efectivoDeclarado,
                            BigDecimal diferencia, String observaciones) {
    }

    private final JdbcClient jdbc;
    private final AppProperties props;

    public ReporteService(JdbcClient jdbc, AppProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    /** Valida rango y permisos; devuelve los parámetros comunes de filtro. */
    private Map<String, Object> parametros(ContextoSucursal ctx, Filtro f) {
        if (!ctx.rol().esSupervisor()) {
            throw NegocioException.prohibido("Los reportes son para encargados y administradores.");
        }
        if (f.alcance() == Alcance.CADENA && !ctx.rol().esAdmin()) {
            throw NegocioException.prohibido("El reporte consolidado de la cadena es solo para administradores.");
        }
        if (f.hasta().isBefore(f.desde())) {
            throw NegocioException.invalido("RANGO_INVALIDO", "La fecha final es anterior a la inicial.");
        }
        if (ChronoUnit.DAYS.between(f.desde(), f.hasta()) > 366) {
            throw NegocioException.invalido("RANGO_INVALIDO", "El rango máximo es de un año.");
        }
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("desde", f.desde());
        p.put("hasta", f.hasta());
        p.put("zona", props.zonaHoraria());
        p.put("sid", f.alcance() == Alcance.CADENA ? -1L : ctx.sucursalId());
        return p;
    }

    /** Condición estándar sobre ventas (alias v). */
    private static final String FILTRO_VENTAS = """
            (v.creado_en AT TIME ZONE :zona)::date BETWEEN :desde AND :hasta
            AND (:sid = -1 OR v.sucursal_id = :sid)
            """;

    public ResumenComparado resumen(ContextoSucursal ctx, Filtro f) {
        long dias = ChronoUnit.DAYS.between(f.desde(), f.hasta()) + 1;
        LocalDate antHasta = f.desde().minusDays(1);
        LocalDate antDesde = antHasta.minusDays(dias - 1);
        Resumen actual = resumenSimple(ctx, f);
        Resumen anterior = resumenSimple(ctx, new Filtro(antDesde, antHasta, f.alcance()));
        return new ResumenComparado(actual, anterior, antDesde, antHasta);
    }

    private Resumen resumenSimple(ContextoSucursal ctx, Filtro f) {
        Map<String, Object> p = parametros(ctx, f);
        record Fila(int ventas, int anuladas, BigDecimal totalAnulado, BigDecimal total, BigDecimal impuesto,
                    BigDecimal descuento) {
        }
        Fila v = jdbc.sql("""
                SELECT COUNT(*) FILTER (WHERE v.estado = 'COMPLETADA') AS ventas,
                       COUNT(*) FILTER (WHERE v.estado = 'ANULADA') AS anuladas,
                       COALESCE(SUM(v.total) FILTER (WHERE v.estado = 'ANULADA'), 0) AS total_anulado,
                       COALESCE(SUM(v.total) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS total,
                       COALESCE(SUM(v.impuesto) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS impuesto,
                       COALESCE(SUM(v.descuento) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS descuento
                FROM ventas v WHERE\s""" + FILTRO_VENTAS)
                .params(p).query(Fila.class).single();
        record Costo(int unidades, BigDecimal costo) {
        }
        Costo c = jdbc.sql("""
                SELECT COALESCE(SUM(d.cantidad), 0) AS unidades,
                       COALESCE(SUM(d.cantidad * d.costo_unitario), 0) AS costo
                FROM detalle_venta d JOIN ventas v ON v.id = d.venta_id
                WHERE v.estado = 'COMPLETADA' AND\s""" + FILTRO_VENTAS)
                .params(p).query(Costo.class).single();

        BigDecimal neta = v.total().subtract(v.impuesto());
        BigDecimal costo = c.costo().setScale(2, RoundingMode.HALF_UP);
        BigDecimal margen = neta.subtract(costo);
        BigDecimal margenPct = neta.signum() == 0 ? BigDecimal.ZERO
                : margen.multiply(BigDecimal.valueOf(100)).divide(neta, 1, RoundingMode.HALF_UP);
        BigDecimal ticket = v.ventas() == 0 ? BigDecimal.ZERO
                : v.total().divide(BigDecimal.valueOf(v.ventas()), 2, RoundingMode.HALF_UP);
        return new Resumen(v.ventas(), v.anuladas(), v.totalAnulado(), c.unidades(), v.total(), v.impuesto(),
                v.descuento(), neta, costo, margen, margenPct, ticket);
    }

    /** Serie diaria completa (días sin ventas = 0). */
    public List<VentaDiaria> ventasDiarias(ContextoSucursal ctx, Filtro f) {
        return jdbc.sql("""
                SELECT d::date AS fecha, COALESCE(x.ventas, 0) AS ventas, COALESCE(x.total, 0) AS total
                FROM generate_series(CAST(:desde AS date), CAST(:hasta AS date), INTERVAL '1 day') d
                LEFT JOIN (
                    SELECT (v.creado_en AT TIME ZONE :zona)::date AS dia, COUNT(*) AS ventas, SUM(v.total) AS total
                    FROM ventas v WHERE v.estado = 'COMPLETADA' AND\s""" + FILTRO_VENTAS + """
                    GROUP BY 1
                ) x ON x.dia = d::date
                ORDER BY 1""")
                .params(parametros(ctx, f)).query(VentaDiaria.class).list();
    }

    public List<MetodoPagoTotal> metodosPago(ContextoSucursal ctx, Filtro f) {
        return jdbc.sql("""
                SELECT p.metodo, COUNT(*) AS transacciones, SUM(p.monto) AS total
                FROM pagos_venta p JOIN ventas v ON v.id = p.venta_id
                WHERE v.estado = 'COMPLETADA' AND\s""" + FILTRO_VENTAS + """
                GROUP BY p.metodo ORDER BY total DESC""")
                .params(parametros(ctx, f)).query(MetodoPagoTotal.class).list();
    }

    public List<ProductoTop> topProductos(ContextoSucursal ctx, Filtro f, String orden, int limite) {
        String ordenSql = "UNIDADES".equals(orden) ? "unidades DESC" : "MARGEN".equals(orden) ? "margen DESC" : "total DESC";
        Map<String, Object> p = parametros(ctx, f);
        p.put("lim", Math.max(1, Math.min(limite, 50)));
        return jdbc.sql("""
                SELECT pr.id AS producto_id, pr.sku, pr.nombre_comercial, pr.presentacion,
                       SUM(d.cantidad) AS unidades, SUM(d.total) AS total,
                       ROUND(SUM(d.total - d.impuesto - d.cantidad * d.costo_unitario), 2) AS margen
                FROM detalle_venta d
                JOIN ventas v ON v.id = d.venta_id
                JOIN productos pr ON pr.id = d.producto_id
                WHERE v.estado = 'COMPLETADA' AND\s""" + FILTRO_VENTAS + """
                GROUP BY pr.id, pr.sku, pr.nombre_comercial, pr.presentacion
                ORDER BY\s""" + ordenSql + " LIMIT :lim")
                .params(p).query(ProductoTop.class).list();
    }

    /** Comparativo entre sucursales (solo ADMIN, siempre alcance cadena). */
    public List<SucursalTotal> porSucursal(ContextoSucursal ctx, Filtro f) {
        Map<String, Object> p = parametros(ctx, new Filtro(f.desde(), f.hasta(), Alcance.CADENA));
        return jdbc.sql("""
                SELECT s.id AS sucursal_id, s.codigo, s.nombre,
                       COALESCE(x.ventas, 0) AS ventas, COALESCE(x.total, 0) AS total,
                       CASE WHEN COALESCE(x.ventas, 0) = 0 THEN 0 ELSE ROUND(x.total / x.ventas, 2) END AS ticket_promedio,
                       COALESCE(m.margen, 0) AS margen_bruto
                FROM sucursales s
                LEFT JOIN (
                    SELECT v.sucursal_id, COUNT(*) AS ventas, SUM(v.total) AS total
                    FROM ventas v WHERE v.estado = 'COMPLETADA' AND\s""" + FILTRO_VENTAS + """
                    GROUP BY v.sucursal_id
                ) x ON x.sucursal_id = s.id
                LEFT JOIN (
                    SELECT v.sucursal_id, ROUND(SUM(d.total - d.impuesto - d.cantidad * d.costo_unitario), 2) AS margen
                    FROM detalle_venta d JOIN ventas v ON v.id = d.venta_id
                    WHERE v.estado = 'COMPLETADA' AND\s""" + FILTRO_VENTAS + """
                    GROUP BY v.sucursal_id
                ) m ON m.sucursal_id = s.id
                WHERE s.activa
                ORDER BY total DESC""")
                .params(p).query(SucursalTotal.class).list();
    }

    public List<CajeroTotal> porCajero(ContextoSucursal ctx, Filtro f) {
        return jdbc.sql("""
                SELECT u.nombre_completo AS cajero, s.codigo AS sucursal,
                       COUNT(*) FILTER (WHERE v.estado = 'COMPLETADA') AS ventas,
                       COUNT(*) FILTER (WHERE v.estado = 'ANULADA') AS anuladas,
                       COALESCE(SUM(v.total) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS total
                FROM ventas v JOIN usuarios u ON u.id = v.usuario_id JOIN sucursales s ON s.id = v.sucursal_id
                WHERE\s""" + FILTRO_VENTAS + """
                GROUP BY u.nombre_completo, s.codigo ORDER BY total DESC""")
                .params(parametros(ctx, f)).query(CajeroTotal.class).list();
    }

    /** Foto actual del inventario valorizado (no depende del rango de fechas). */
    public List<InventarioValorizado> inventarioValorizado(ContextoSucursal ctx, Alcance alcance) {
        Map<String, Object> p = parametros(ctx, new Filtro(LocalDate.now(), LocalDate.now(), alcance));
        p.put("dias", 90);
        return jdbc.sql("""
                SELECT s.id AS sucursal_id, s.codigo, s.nombre,
                       COUNT(DISTINCT l.producto_id) AS productos,
                       COALESCE(SUM(l.cantidad), 0) AS unidades,
                       COALESCE(ROUND(SUM(l.cantidad * l.costo_unitario), 2), 0) AS valor_costo,
                       COALESCE(SUM(l.cantidad * pr.precio_venta), 0) AS valor_venta,
                       COALESCE(SUM(l.cantidad) FILTER (WHERE l.fecha_vencimiento BETWEEN CURRENT_DATE AND CURRENT_DATE + :dias), 0) AS unidades_por_vencer,
                       COALESCE(ROUND(SUM(l.cantidad * l.costo_unitario) FILTER (WHERE l.fecha_vencimiento BETWEEN CURRENT_DATE AND CURRENT_DATE + :dias), 2), 0) AS valor_por_vencer,
                       COALESCE(SUM(l.cantidad) FILTER (WHERE l.fecha_vencimiento < CURRENT_DATE), 0) AS unidades_vencidas,
                       COALESCE(ROUND(SUM(l.cantidad * l.costo_unitario) FILTER (WHERE l.fecha_vencimiento < CURRENT_DATE), 2), 0) AS valor_vencido
                FROM sucursales s
                LEFT JOIN lotes l ON l.sucursal_id = s.id AND l.cantidad > 0
                LEFT JOIN productos pr ON pr.id = l.producto_id
                WHERE s.activa AND (:sid = -1 OR s.id = :sid)
                GROUP BY s.id, s.codigo, s.nombre ORDER BY s.nombre""")
                .params(p).query(InventarioValorizado.class).list();
    }

    public List<CorteCaja> cortes(ContextoSucursal ctx, Filtro f) {
        return jdbc.sql("""
                SELECT t.id AS turno_id, s.codigo AS sucursal, c.nombre AS caja, u.nombre_completo AS cajero,
                       t.abierto_en, t.cerrado_en, t.efectivo_esperado, t.efectivo_declarado, t.diferencia, t.observaciones
                FROM cajas_turnos t
                JOIN sucursales s ON s.id = t.sucursal_id
                JOIN cajas c ON c.id = t.caja_id
                JOIN usuarios u ON u.id = t.usuario_id
                WHERE t.estado = 'CERRADO'
                  AND (t.abierto_en AT TIME ZONE :zona)::date BETWEEN :desde AND :hasta
                  AND (:sid = -1 OR t.sucursal_id = :sid)
                ORDER BY t.cerrado_en DESC LIMIT 500""")
                .params(parametros(ctx, f)).query(CorteCaja.class).list();
    }

    /** Exporta el detalle de ventas a CSV (separador ';' y BOM para abrir bien en Excel en español). */
    public void exportarCsv(ContextoSucursal ctx, Filtro f, Writer out) throws IOException {
        Map<String, Object> p = parametros(ctx, f);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        out.write('﻿');
        out.write("fecha;sucursal;numero;estado;cajero;sku;producto;cantidad;precio_unitario;descuento;iva;total;costo_unitario;metodos_pago\n");
        jdbc.sql("""
                SELECT v.creado_en AT TIME ZONE :zona AS fecha, s.codigo AS sucursal, v.numero, v.estado,
                       u.nombre_completo AS cajero, pr.sku, pr.nombre_comercial, d.cantidad, d.precio_unitario,
                       d.descuento, d.impuesto, d.total, d.costo_unitario,
                       (SELECT string_agg(DISTINCT pv.metodo, '+') FROM pagos_venta pv WHERE pv.venta_id = v.id) AS metodos
                FROM detalle_venta d
                JOIN ventas v ON v.id = d.venta_id
                JOIN sucursales s ON s.id = v.sucursal_id
                JOIN usuarios u ON u.id = v.usuario_id
                JOIN productos pr ON pr.id = d.producto_id
                WHERE\s""" + FILTRO_VENTAS + " ORDER BY v.creado_en, v.id, d.id")
                .params(p)
                .query(rs -> {
                    try {
                        out.write(String.join(";",
                                rs.getTimestamp("fecha").toLocalDateTime().format(fmt),
                                rs.getString("sucursal"), rs.getString("numero"), rs.getString("estado"),
                                csv(rs.getString("cajero")), rs.getString("sku"), csv(rs.getString("nombre_comercial")),
                                rs.getString("cantidad"), rs.getString("precio_unitario"), rs.getString("descuento"),
                                rs.getString("impuesto"), rs.getString("total"), rs.getString("costo_unitario"),
                                String.valueOf(rs.getString("metodos"))));
                        out.write('\n');
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                });
    }

    /** Escapa un campo CSV y neutraliza inyección de fórmulas (=, +, -, @). */
    private static String csv(String s) {
        if (s == null) {
            return "";
        }
        String v = s;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        if (v.contains(";") || v.contains("\"") || v.contains("\n")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
