package com.farmacia.pos.reporte;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.config.AppProperties;
import com.farmacia.pos.reporte.ReporteDtos.Alcance;
import com.farmacia.pos.reporte.ReporteDtos.CajeroTotal;
import com.farmacia.pos.reporte.ReporteDtos.CategoriaTotal;
import com.farmacia.pos.reporte.ReporteDtos.CorteCaja;
import com.farmacia.pos.reporte.ReporteDtos.Filtro;
import com.farmacia.pos.reporte.ReporteDtos.FiltroParams;
import com.farmacia.pos.reporte.ReporteDtos.FranjaHoraria;
import com.farmacia.pos.reporte.ReporteDtos.InventarioValorizado;
import com.farmacia.pos.reporte.ReporteDtos.MetodoPagoTotal;
import com.farmacia.pos.reporte.ReporteDtos.PaginaReporte;
import com.farmacia.pos.reporte.ReporteDtos.ProductoTop;
import com.farmacia.pos.reporte.ReporteDtos.Resumen;
import com.farmacia.pos.reporte.ReporteDtos.ResumenComparado;
import com.farmacia.pos.reporte.ReporteDtos.SucursalTotal;
import com.farmacia.pos.reporte.ReporteDtos.TablaReporte;
import com.farmacia.pos.reporte.ReporteDtos.VentaDiaria;
import com.farmacia.pos.reporte.ReporteDtos.VentaListado;
import com.farmacia.pos.seguridad.AccesoSucursalService;
import com.farmacia.pos.seguridad.ContextoSucursal;

/**
 * Reportes de control de ventas multisucursal. Solo supervisores.
 * <ul>
 *   <li>Fechas en la zona horaria de la aplicación; ventas por fecha de venta, devoluciones por fecha de devolución.</li>
 *   <li>Montos netos: venta neta = (total − IVA) − (devuelto − IVA devuelto);
 *       costo neto = costo vendido − costo de lo reintegrado al inventario (la merma sigue siendo costo).</li>
 *   <li>Todos los totales se calculan en SQL/BigDecimal sobre el filtro completo (no solo la página).</li>
 * </ul>
 */
@Service
public class ReporteService {

    private static final int TAMANO_MAX = 200;

    private final JdbcClient jdbc;
    private final AppProperties props;
    private final AccesoSucursalService acceso;

    public ReporteService(JdbcClient jdbc, AppProperties props, AccesoSucursalService acceso) {
        this.jdbc = jdbc;
        this.props = props;
        this.acceso = acceso;
    }

    // ---------------------------------------------------------------------
    // Filtro y permisos
    // ---------------------------------------------------------------------
    public Filtro resolver(ContextoSucursal ctx, FiltroParams p) {
        if (!ctx.rol().esSupervisor()) {
            throw NegocioException.prohibido("Los reportes son para encargados y administradores.");
        }
        LocalDate hasta = p.hasta() != null ? p.hasta() : LocalDate.now(props.zona());
        LocalDate desde = p.desde() != null ? p.desde() : hasta.minusDays(29);
        if (hasta.isBefore(desde)) {
            throw NegocioException.invalido("RANGO_INVALIDO", "La fecha final es anterior a la inicial.");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) > 366) {
            throw NegocioException.invalido("RANGO_INVALIDO", "El rango máximo es de un año.");
        }
        long sid;
        if (p.alcance() == Alcance.CADENA) {
            if (!ctx.rol().esAdmin()) {
                throw NegocioException.prohibido("El reporte consolidado de la cadena es solo para administradores.");
            }
            sid = -1;
        } else if (p.sucursalId() != null) {
            if (!acceso.puedeOperar(ctx.usuario(), p.sucursalId())) {
                throw NegocioException.prohibido("No tiene acceso a los reportes de esa sucursal.");
            }
            sid = p.sucursalId();
        } else {
            sid = ctx.sucursalId();
        }
        return new Filtro(desde, hasta, sid);
    }

    private Map<String, Object> params(Filtro f) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("desde", f.desde());
        p.put("hasta", f.hasta());
        p.put("zona", props.zonaHoraria());
        p.put("sid", f.sid());
        return p;
    }

    /** Condición estándar sobre ventas (alias v). */
    private static final String F_VENTAS = """
            (v.creado_en AT TIME ZONE :zona)::date BETWEEN :desde AND :hasta
            AND (:sid = -1 OR v.sucursal_id = :sid)
            """;

    /** Condición estándar sobre devoluciones (alias dv), por fecha de la devolución. */
    private static final String F_DEVOLUCIONES = """
            (dv.creado_en AT TIME ZONE :zona)::date BETWEEN :desde AND :hasta
            AND (:sid = -1 OR dv.sucursal_id = :sid)
            """;

    // ---------------------------------------------------------------------
    // KPI
    // ---------------------------------------------------------------------
    public ResumenComparado resumen(ContextoSucursal ctx, FiltroParams p) {
        Filtro f = resolver(ctx, p);
        long dias = ChronoUnit.DAYS.between(f.desde(), f.hasta()) + 1;
        LocalDate antHasta = f.desde().minusDays(1);
        LocalDate antDesde = antHasta.minusDays(dias - 1);
        return new ResumenComparado(resumenSimple(f), resumenSimple(new Filtro(antDesde, antHasta, f.sid())),
                antDesde, antHasta, f.sid() == -1 ? "CADENA" : String.valueOf(f.sid()));
    }

    private Resumen resumenSimple(Filtro f) {
        Map<String, Object> p = params(f);
        record V(int ventas, int anuladas, BigDecimal totalAnulado, BigDecimal total, BigDecimal impuesto,
                 BigDecimal descuento) {
        }
        V v = jdbc.sql("""
                SELECT COUNT(*) FILTER (WHERE v.estado = 'COMPLETADA') AS ventas,
                       COUNT(*) FILTER (WHERE v.estado = 'ANULADA') AS anuladas,
                       COALESCE(SUM(v.total) FILTER (WHERE v.estado = 'ANULADA'), 0) AS total_anulado,
                       COALESCE(SUM(v.total) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS total,
                       COALESCE(SUM(v.impuesto) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS impuesto,
                       COALESCE(SUM(v.descuento) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS descuento
                FROM ventas v WHERE\s""" + F_VENTAS)
                .params(p).query(V.class).single();
        record C(int unidades, BigDecimal costo) {
        }
        C c = jdbc.sql("""
                SELECT COALESCE(SUM(d.cantidad), 0) AS unidades, COALESCE(SUM(d.cantidad * d.costo_unitario), 0) AS costo
                FROM detalle_venta d JOIN ventas v ON v.id = d.venta_id
                WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS)
                .params(p).query(C.class).single();
        record D(int devoluciones, BigDecimal total, BigDecimal impuesto, BigDecimal costoReintegrado) {
        }
        D d = jdbc.sql("""
                SELECT COUNT(*) AS devoluciones, COALESCE(SUM(dv.total), 0) AS total, COALESCE(SUM(dv.impuesto), 0) AS impuesto,
                       COALESCE((SELECT SUM(dd.cantidad * dd.costo_unitario) FROM detalle_devolucion dd
                                 JOIN devoluciones dv ON dv.id = dd.devolucion_id
                                 WHERE dd.reintegrado AND\s""" + F_DEVOLUCIONES + """
                       ), 0) AS costo_reintegrado
                FROM devoluciones dv WHERE\s""" + F_DEVOLUCIONES)
                .params(p).query(D.class).single();

        BigDecimal totalNeto = v.total().subtract(d.total());
        BigDecimal ventaNeta = v.total().subtract(v.impuesto()).subtract(d.total().subtract(d.impuesto()));
        BigDecimal costo = c.costo().subtract(d.costoReintegrado()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal margen = ventaNeta.subtract(costo);
        BigDecimal margenPct = ventaNeta.signum() == 0 ? BigDecimal.ZERO
                : margen.multiply(BigDecimal.valueOf(100)).divide(ventaNeta, 1, RoundingMode.HALF_UP);
        BigDecimal ticket = v.ventas() == 0 ? BigDecimal.ZERO
                : v.total().divide(BigDecimal.valueOf(v.ventas()), 2, RoundingMode.HALF_UP);
        return new Resumen(v.ventas(), v.anuladas(), v.totalAnulado(), c.unidades(), v.total(), v.impuesto(),
                v.descuento(), d.devoluciones(), d.total(), totalNeto, ventaNeta, costo, margen, margenPct, ticket);
    }

    // ---------------------------------------------------------------------
    // Series y desgloses (tablas completas con totales)
    // ---------------------------------------------------------------------
    public TablaReporte<VentaDiaria> ventasDiarias(ContextoSucursal ctx, FiltroParams fp) {
        Filtro f = resolver(ctx, fp);
        List<VentaDiaria> filas = jdbc.sql("""
                SELECT d::date AS fecha, COALESCE(x.ventas, 0) AS ventas, COALESCE(x.total, 0) AS total,
                       COALESCE(y.devuelto, 0) AS devuelto, COALESCE(x.total, 0) - COALESCE(y.devuelto, 0) AS neto
                FROM generate_series(CAST(:desde AS date), CAST(:hasta AS date), INTERVAL '1 day') d
                LEFT JOIN (
                    SELECT (v.creado_en AT TIME ZONE :zona)::date AS dia, COUNT(*) AS ventas, SUM(v.total) AS total
                    FROM ventas v WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS + """
                    GROUP BY 1
                ) x ON x.dia = d::date
                LEFT JOIN (
                    SELECT (dv.creado_en AT TIME ZONE :zona)::date AS dia, SUM(dv.total) AS devuelto
                    FROM devoluciones dv WHERE\s""" + F_DEVOLUCIONES + """
                    GROUP BY 1
                ) y ON y.dia = d::date
                ORDER BY 1""")
                .params(params(f)).query(VentaDiaria.class).list();
        return new TablaReporte<>(filas, totales(filas, Map.of(
                "ventas", VentaDiaria::ventas, "total", VentaDiaria::total,
                "devuelto", VentaDiaria::devuelto, "neto", VentaDiaria::neto)));
    }

    /** Ventas por hora del día (0–23) en la zona de la app: detecta horas pico para turnos y personal. */
    public TablaReporte<FranjaHoraria> franjasHorarias(ContextoSucursal ctx, FiltroParams fp) {
        Filtro f = resolver(ctx, fp);
        List<FranjaHoraria> filas = jdbc.sql("""
                SELECT h AS hora, COALESCE(x.ventas, 0) AS ventas, COALESCE(x.total, 0) AS total,
                       CASE WHEN COALESCE(x.ventas, 0) = 0 THEN 0 ELSE ROUND(x.total / x.ventas, 2) END AS ticket_promedio
                FROM generate_series(0, 23) h
                LEFT JOIN (
                    SELECT EXTRACT(HOUR FROM v.creado_en AT TIME ZONE :zona)::int AS hora, COUNT(*) AS ventas, SUM(v.total) AS total
                    FROM ventas v WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS + """
                    GROUP BY 1
                ) x ON x.hora = h
                ORDER BY h""")
                .params(params(f)).query(FranjaHoraria.class).list();
        return new TablaReporte<>(filas, totales(filas, Map.of("ventas", FranjaHoraria::ventas, "total", FranjaHoraria::total)));
    }

    public TablaReporte<MetodoPagoTotal> metodosPago(ContextoSucursal ctx, FiltroParams fp) {
        Filtro f = resolver(ctx, fp);
        List<MetodoPagoTotal> filas = jdbc.sql("""
                SELECT p.metodo, COUNT(*) AS transacciones, SUM(p.monto) AS total
                FROM pagos_venta p JOIN ventas v ON v.id = p.venta_id
                WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS + """
                GROUP BY p.metodo ORDER BY total DESC""")
                .params(params(f)).query(MetodoPagoTotal.class).list();
        return new TablaReporte<>(filas, totales(filas, Map.of(
                "transacciones", MetodoPagoTotal::transacciones, "total", MetodoPagoTotal::total)));
    }

    public TablaReporte<CategoriaTotal> categorias(ContextoSucursal ctx, FiltroParams fp) {
        Filtro f = resolver(ctx, fp);
        List<CategoriaTotal> filas = jdbc.sql("""
                WITH x AS (
                    SELECT COALESCE(c.nombre, 'Sin categoría') AS categoria, COUNT(DISTINCT d.producto_id) AS productos,
                           SUM(d.cantidad) AS unidades, SUM(d.total) AS total,
                           ROUND(SUM(d.total - d.impuesto - d.cantidad * d.costo_unitario), 2) AS margen
                    FROM detalle_venta d
                    JOIN ventas v ON v.id = d.venta_id
                    JOIN productos pr ON pr.id = d.producto_id
                    LEFT JOIN categorias c ON c.id = pr.categoria_id
                    WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS + """
                    GROUP BY 1
                )
                SELECT x.*, ROUND(100 * x.total / NULLIF(SUM(x.total) OVER (), 0), 1) AS participacion_pct
                FROM x ORDER BY total DESC""")
                .params(params(f)).query(CategoriaTotal.class).list();
        return new TablaReporte<>(filas, totales(filas, Map.of(
                "unidades", CategoriaTotal::unidades, "total", CategoriaTotal::total, "margen", CategoriaTotal::margen)));
    }

    /** Comparativo de la cadena (solo ADMIN). */
    public TablaReporte<SucursalTotal> porSucursal(ContextoSucursal ctx, FiltroParams fp) {
        Filtro f = resolver(ctx, new FiltroParams(fp.desde(), fp.hasta(), Alcance.CADENA, null));
        List<SucursalTotal> filas = jdbc.sql("""
                SELECT s.id AS sucursal_id, s.codigo, s.nombre,
                       COALESCE(x.ventas, 0) AS ventas, COALESCE(x.total, 0) AS total, COALESCE(y.devuelto, 0) AS devuelto,
                       CASE WHEN COALESCE(x.ventas, 0) = 0 THEN 0 ELSE ROUND(x.total / x.ventas, 2) END AS ticket_promedio,
                       COALESCE(m.margen, 0) - COALESCE(y.margen_devuelto, 0) AS margen_bruto
                FROM sucursales s
                LEFT JOIN (
                    SELECT v.sucursal_id, COUNT(*) AS ventas, SUM(v.total) AS total
                    FROM ventas v WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS + """
                    GROUP BY v.sucursal_id
                ) x ON x.sucursal_id = s.id
                LEFT JOIN (
                    SELECT v.sucursal_id, ROUND(SUM(d.total - d.impuesto - d.cantidad * d.costo_unitario), 2) AS margen
                    FROM detalle_venta d JOIN ventas v ON v.id = d.venta_id
                    WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS + """
                    GROUP BY v.sucursal_id
                ) m ON m.sucursal_id = s.id
                LEFT JOIN (
                    SELECT dv.sucursal_id, SUM(dd.total) AS devuelto,
                           ROUND(SUM(dd.total - dd.impuesto - CASE WHEN dd.reintegrado THEN dd.cantidad * dd.costo_unitario ELSE 0 END), 2) AS margen_devuelto
                    FROM detalle_devolucion dd JOIN devoluciones dv ON dv.id = dd.devolucion_id
                    WHERE\s""" + F_DEVOLUCIONES + """
                    GROUP BY dv.sucursal_id
                ) y ON y.sucursal_id = s.id
                WHERE s.activa
                ORDER BY total DESC""")
                .params(params(f)).query(SucursalTotal.class).list();
        return new TablaReporte<>(filas, totales(filas, Map.of(
                "ventas", SucursalTotal::ventas, "total", SucursalTotal::total, "devuelto", SucursalTotal::devuelto,
                "margenBruto", SucursalTotal::margenBruto)));
    }

    /** Foto actual del inventario valorizado (no depende del rango de fechas). */
    public TablaReporte<InventarioValorizado> inventarioValorizado(ContextoSucursal ctx, FiltroParams fp) {
        Filtro f = resolver(ctx, fp);
        Map<String, Object> p = params(f);
        p.put("dias", 90);
        List<InventarioValorizado> filas = jdbc.sql("""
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
        return new TablaReporte<>(filas, totales(filas, Map.of(
                "unidades", InventarioValorizado::unidades, "valorCosto", InventarioValorizado::valorCosto,
                "valorVenta", InventarioValorizado::valorVenta, "valorPorVencer", InventarioValorizado::valorPorVencer,
                "valorVencido", InventarioValorizado::valorVencido)));
    }

    // ---------------------------------------------------------------------
    // Tablas paginadas (totales sobre todo el filtro)
    // ---------------------------------------------------------------------
    public PaginaReporte<ProductoTop> topProductos(ContextoSucursal ctx, FiltroParams fp, String orden, int pagina, int tamano) {
        Filtro f = resolver(ctx, fp);
        String ordenSql = switch (orden == null ? "" : orden) {
            case "UNIDADES" -> "unidades DESC, total DESC";
            case "MARGEN" -> "margen DESC, total DESC";
            default -> "total DESC, unidades DESC";
        };
        String base = """
                SELECT pr.id AS producto_id, pr.sku, pr.nombre_comercial, pr.presentacion,
                       COALESCE(c.nombre, 'Sin categoría') AS categoria,
                       SUM(d.cantidad) AS unidades, SUM(d.total) AS total,
                       ROUND(SUM(d.total - d.impuesto - d.cantidad * d.costo_unitario), 2) AS margen
                FROM detalle_venta d
                JOIN ventas v ON v.id = d.venta_id
                JOIN productos pr ON pr.id = d.producto_id
                LEFT JOIN categorias c ON c.id = pr.categoria_id
                WHERE v.estado = 'COMPLETADA' AND\s""" + F_VENTAS + """
                GROUP BY pr.id, pr.sku, pr.nombre_comercial, pr.presentacion, c.nombre
                """;
        return paginar(f, base, ordenSql, pagina, tamano, ProductoTop.class, """
                SELECT COUNT(*) AS filas, COALESCE(SUM(unidades), 0) AS unidades, COALESCE(SUM(total), 0) AS total,
                       COALESCE(SUM(margen), 0) AS margen FROM base""");
    }

    public PaginaReporte<CajeroTotal> porCajero(ContextoSucursal ctx, FiltroParams fp, int pagina, int tamano) {
        Filtro f = resolver(ctx, fp);
        String base = """
                SELECT u.nombre_completo AS cajero, s.codigo AS sucursal,
                       COUNT(*) FILTER (WHERE v.estado = 'COMPLETADA') AS ventas,
                       COUNT(*) FILTER (WHERE v.estado = 'ANULADA') AS anuladas,
                       COALESCE(SUM(v.total) FILTER (WHERE v.estado = 'COMPLETADA'), 0) AS total
                FROM ventas v JOIN usuarios u ON u.id = v.usuario_id JOIN sucursales s ON s.id = v.sucursal_id
                WHERE\s""" + F_VENTAS + """
                GROUP BY u.nombre_completo, s.codigo
                """;
        return paginar(f, base, "total DESC, cajero", pagina, tamano, CajeroTotal.class, """
                SELECT COUNT(*) AS filas, COALESCE(SUM(ventas), 0) AS ventas, COALESCE(SUM(anuladas), 0) AS anuladas,
                       COALESCE(SUM(total), 0) AS total FROM base""");
    }

    public PaginaReporte<CorteCaja> cortes(ContextoSucursal ctx, FiltroParams fp, boolean soloDiferencias, int pagina, int tamano) {
        Filtro f = resolver(ctx, fp);
        String base = """
                SELECT t.id AS turno_id, s.codigo AS sucursal, c.nombre AS caja, u.nombre_completo AS cajero,
                       t.abierto_en, t.cerrado_en, t.efectivo_esperado, t.efectivo_declarado, t.diferencia, t.observaciones
                FROM cajas_turnos t
                JOIN sucursales s ON s.id = t.sucursal_id
                JOIN cajas c ON c.id = t.caja_id
                JOIN usuarios u ON u.id = t.usuario_id
                WHERE t.estado = 'CERRADO'
                  AND (t.abierto_en AT TIME ZONE :zona)::date BETWEEN :desde AND :hasta
                  AND (:sid = -1 OR t.sucursal_id = :sid)
                """ + (soloDiferencias ? " AND t.diferencia <> 0\n" : "");
        return paginar(f, base, "cerrado_en DESC", pagina, tamano, CorteCaja.class, """
                SELECT COUNT(*) AS filas, COALESCE(SUM(efectivo_esperado), 0) AS efectivo_esperado,
                       COALESCE(SUM(efectivo_declarado), 0) AS efectivo_declarado, COALESCE(SUM(diferencia), 0) AS diferencia,
                       COALESCE(SUM(diferencia) FILTER (WHERE diferencia < 0), 0) AS faltantes,
                       COALESCE(SUM(diferencia) FILTER (WHERE diferencia > 0), 0) AS sobrantes,
                       COUNT(*) FILTER (WHERE diferencia <> 0) AS con_diferencia FROM base""");
    }

    /** Listado de ventas del filtro (todas las estados), para revisar e imprimir. */
    public PaginaReporte<VentaListado> ventas(ContextoSucursal ctx, FiltroParams fp, int pagina, int tamano) {
        Filtro f = resolver(ctx, fp);
        String base = """
                SELECT v.id, v.creado_en, s.codigo AS sucursal, v.numero, v.tipo_documento, v.estado,
                       u.nombre_completo AS cajero,
                       (SELECT string_agg(DISTINCT pv.metodo, ', ') FROM pagos_venta pv WHERE pv.venta_id = v.id) AS metodos,
                       (SELECT COALESCE(SUM(d.cantidad), 0) FROM detalle_venta d WHERE d.venta_id = v.id) AS articulos,
                       v.total,
                       (SELECT COALESCE(SUM(dv.total), 0) FROM devoluciones dv WHERE dv.venta_id = v.id) AS devuelto
                FROM ventas v JOIN sucursales s ON s.id = v.sucursal_id JOIN usuarios u ON u.id = v.usuario_id
                WHERE\s""" + F_VENTAS;
        return paginar(f, base, "creado_en DESC, id DESC", pagina, tamano, VentaListado.class, """
                SELECT COUNT(*) AS filas,
                       COALESCE(SUM(total) FILTER (WHERE estado = 'COMPLETADA'), 0) AS total,
                       COALESCE(SUM(devuelto) FILTER (WHERE estado = 'COMPLETADA'), 0) AS devuelto,
                       COALESCE(SUM(total - devuelto) FILTER (WHERE estado = 'COMPLETADA'), 0) AS neto,
                       COALESCE(SUM(articulos) FILTER (WHERE estado = 'COMPLETADA'), 0) AS articulos,
                       COUNT(*) FILTER (WHERE estado = 'ANULADA') AS anuladas FROM base""");
    }

    /**
     * Ejecuta {@code base} paginada con {@code orden} y calcula, sobre la misma base completa,
     * el número de filas (columna "filas") y los totales que devuelve {@code sqlTotales}.
     */
    private <T> PaginaReporte<T> paginar(Filtro f, String base, String orden, int pagina, int tamano, Class<T> tipo,
                                         String sqlTotales) {
        int t = Math.max(1, Math.min(tamano, TAMANO_MAX));
        int pg = Math.max(0, pagina);
        Map<String, Object> p = params(f);
        p.put("lim", t);
        p.put("off", pg * t);
        List<T> contenido = jdbc.sql("WITH base AS (" + base + ") SELECT * FROM base ORDER BY " + orden
                        + " LIMIT :lim OFFSET :off")
                .params(p).query(tipo).list();
        Map<String, Object> totales = new LinkedHashMap<>();
        jdbc.sql("WITH base AS (" + base + ") " + sqlTotales).params(p).query(rs -> {
            var md = rs.getMetaData();
            for (int i = 1; i <= md.getColumnCount(); i++) {
                totales.put(camel(md.getColumnLabel(i)), rs.getObject(i));
            }
        });
        long filas = ((Number) totales.remove("filas")).longValue();
        return new ReporteDtos.PaginaReporte<>(contenido, pg, t, filas, totales);
    }

    private static <T> Map<String, Object> totales(List<T> filas, Map<String, Function<T, ?>> columnas) {
        Map<String, Object> out = new LinkedHashMap<>();
        columnas.forEach((nombre, getter) -> {
            boolean decimal = false;
            BigDecimal suma = BigDecimal.ZERO;
            for (T fila : filas) {
                Object v = getter.apply(fila);
                if (v instanceof BigDecimal b) {
                    decimal = true;
                    suma = suma.add(b);
                } else if (v instanceof Number n) {
                    suma = suma.add(BigDecimal.valueOf(n.longValue()));
                }
            }
            out.put(nombre, decimal ? suma : suma.longValueExact());
        });
        return out;
    }

    private static String camel(String s) {
        StringBuilder sb = new StringBuilder();
        boolean mayus = false;
        for (char ch : s.toCharArray()) {
            if (ch == '_') {
                mayus = true;
            } else {
                sb.append(mayus ? Character.toUpperCase(ch) : ch);
                mayus = false;
            }
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------------
    // Exportación
    // ---------------------------------------------------------------------
    /** Detalle de ventas en CSV (separador ';' + BOM para Excel en español; protegido contra inyección de fórmulas). */
    public void exportarCsv(ContextoSucursal ctx, FiltroParams fp, Writer out) throws IOException {
        Filtro f = resolver(ctx, fp);
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
        out.write('﻿');
        out.write("fecha;sucursal;numero;estado;cajero;sku;producto;categoria;cantidad;cantidad_devuelta;precio_unitario;"
                + "descuento;iva;total;total_devuelto;costo_unitario;metodos_pago\n");
        jdbc.sql("""
                SELECT v.creado_en AT TIME ZONE :zona AS fecha, s.codigo AS sucursal, v.numero, v.estado,
                       u.nombre_completo AS cajero, pr.sku, pr.nombre_comercial, c.nombre AS categoria, d.cantidad,
                       COALESCE(dd.cantidad, 0) AS cantidad_devuelta, d.precio_unitario, d.descuento, d.impuesto, d.total,
                       COALESCE(dd.total, 0) AS total_devuelto, d.costo_unitario,
                       (SELECT string_agg(DISTINCT pv.metodo, '+') FROM pagos_venta pv WHERE pv.venta_id = v.id) AS metodos
                FROM detalle_venta d
                JOIN ventas v ON v.id = d.venta_id
                JOIN sucursales s ON s.id = v.sucursal_id
                JOIN usuarios u ON u.id = v.usuario_id
                JOIN productos pr ON pr.id = d.producto_id
                LEFT JOIN categorias c ON c.id = pr.categoria_id
                LEFT JOIN (SELECT detalle_venta_id, SUM(cantidad) AS cantidad, SUM(total) AS total
                           FROM detalle_devolucion GROUP BY detalle_venta_id) dd ON dd.detalle_venta_id = d.id
                WHERE\s""" + F_VENTAS + " ORDER BY v.creado_en, v.id, d.id")
                .params(params(f))
                .query(rs -> {
                    try {
                        out.write(String.join(";",
                                rs.getTimestamp("fecha").toLocalDateTime().format(fmt),
                                rs.getString("sucursal"), rs.getString("numero"), rs.getString("estado"),
                                csv(rs.getString("cajero")), rs.getString("sku"), csv(rs.getString("nombre_comercial")),
                                csv(rs.getString("categoria")), rs.getString("cantidad"), rs.getString("cantidad_devuelta"),
                                rs.getString("precio_unitario"), rs.getString("descuento"), rs.getString("impuesto"),
                                rs.getString("total"), rs.getString("total_devuelto"), rs.getString("costo_unitario"),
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
