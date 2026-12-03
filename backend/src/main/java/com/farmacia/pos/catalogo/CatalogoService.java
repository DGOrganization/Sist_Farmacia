package com.farmacia.pos.catalogo;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.catalogo.CatalogoDtos.Alerta;
import com.farmacia.pos.catalogo.CatalogoDtos.ExistenciaSucursal;
import com.farmacia.pos.catalogo.CatalogoDtos.LoteInfo;
import com.farmacia.pos.catalogo.CatalogoDtos.Opcion;
import com.farmacia.pos.catalogo.CatalogoDtos.ProductoDetalle;
import com.farmacia.pos.catalogo.CatalogoDtos.ProductoRequest;
import com.farmacia.pos.catalogo.CatalogoDtos.ProductoResumen;
import com.farmacia.pos.catalogo.CatalogoDtos.ResumenAlertas;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.common.Pagina;
import com.farmacia.pos.seguridad.ContextoSucursal;

/**
 * Catálogo farmacéutico y existencias. Toda consulta de stock se calcula para la
 * sucursal activa del contexto; el stock de otras sucursales se expone solo como cantidad.
 */
@Service
public class CatalogoService {

    private static final int MAX_TAMANO = 100;

    private final JdbcClient jdbc;
    private final AuditoriaService auditoria;
    private final int diasAlerta;

    public CatalogoService(JdbcClient jdbc, AuditoriaService auditoria,
                           @Value("${app.inventario.dias-alerta-vencimiento:90}") int diasAlerta) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
        this.diasAlerta = diasAlerta;
    }

    /** Columnas comunes del resumen de producto (requiere parámetros :sid y :dias). */
    private static final String SELECT_RESUMEN = """
            SELECT p.id, p.sku, p.codigo_barras, p.nombre_comercial, p.principio_activo, p.concentracion,
                   p.forma_farmaceutica, p.presentacion, c.nombre AS categoria, l.nombre AS laboratorio,
                   p.precio_venta, p.impuesto_pct, p.requiere_receta, p.controlado,
                   COALESCE(i.existencia, 0) AS stock_local,
                   COALESCE(i.stock_minimo, p.stock_minimo) AS stock_minimo,
                   COALESCE((SELECT SUM(i2.existencia) FROM inventario_sucursal i2
                             JOIN sucursales s2 ON s2.id = i2.sucursal_id AND s2.activa
                             WHERE i2.producto_id = p.id AND i2.sucursal_id <> :sid), 0) AS stock_otras,
                   lv.proximo_vencimiento,
                   lv.vencidos
            FROM productos p
            LEFT JOIN inventario_sucursal i ON i.producto_id = p.id AND i.sucursal_id = :sid
            LEFT JOIN categorias c ON c.id = p.categoria_id
            LEFT JOIN laboratorios l ON l.id = p.laboratorio_id
            LEFT JOIN LATERAL (
                SELECT MIN(lt.fecha_vencimiento) FILTER (WHERE lt.fecha_vencimiento >= CURRENT_DATE) AS proximo_vencimiento,
                       COUNT(*) FILTER (WHERE lt.fecha_vencimiento < CURRENT_DATE) AS vencidos
                FROM lotes lt
                WHERE lt.producto_id = p.id AND lt.sucursal_id = :sid AND lt.cantidad > 0
            ) lv ON TRUE
            """;

    public Pagina<ProductoResumen> buscar(ContextoSucursal ctx, String q, Long categoriaId, Alerta alerta,
                                          int pagina, int tamano) {
        int t = Math.max(1, Math.min(tamano, MAX_TAMANO));
        int p = Math.max(0, pagina);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sid", ctx.sucursalId());
        params.put("dias", diasAlerta);

        StringBuilder where = new StringBuilder(" WHERE p.activo");
        String texto = q == null ? "" : q.trim();
        String[] tokens = texto.isEmpty() ? new String[0] : texto.split("\\s+");
        for (int k = 0; k < Math.min(tokens.length, 6); k++) {
            where.append(" AND p.texto_busqueda LIKE '%' || lower(unaccent(:tok").append(k).append(")) || '%'");
            params.put("tok" + k, escaparLike(tokens[k]));
        }
        if (categoriaId != null) {
            where.append(" AND p.categoria_id = :cat");
            params.put("cat", categoriaId);
        }

        String filtroAlerta = switch (alerta == null ? "" : alerta.name()) {
            case "AGOTADO" -> " WHERE stock_local = 0";
            case "STOCK_BAJO" -> " WHERE stock_local > 0 AND stock_local <= stock_minimo";
            case "POR_VENCER" -> " WHERE proximo_vencimiento <= CURRENT_DATE + :dias";
            case "VENCIDO" -> " WHERE vencidos > 0";
            default -> "";
        };

        String orden;
        if (!texto.isEmpty()) {
            params.put("exacto", texto);
            params.put("prefijo", escaparLike(texto));
            orden = " " + """
                     ORDER BY (codigo_barras = :exacto OR upper(sku) = upper(:exacto)) DESC,
                              (lower(unaccent(nombre_comercial)) LIKE lower(unaccent(:prefijo)) || '%') DESC,
                              (lower(unaccent(coalesce(principio_activo, ''))) LIKE lower(unaccent(:prefijo)) || '%') DESC,
                              nombre_comercial""";
        } else {
            orden = " ORDER BY nombre_comercial";
        }

        String sql = "WITH base AS (" + SELECT_RESUMEN + where + ") "
                + "SELECT base.*, COUNT(*) OVER () AS total FROM base" + filtroAlerta + orden
                + " LIMIT :lim OFFSET :off";
        params.put("lim", t);
        params.put("off", p * t);

        long[] total = {0};
        List<ProductoResumen> filas = jdbc.sql(sql).params(params).query((rs, n) -> {
            total[0] = rs.getLong("total");
            return mapearResumen(rs);
        }).list();
        return new Pagina<>(filas, p, t, total[0]);
    }

    /** Búsqueda exacta para lector de código de barras o SKU. */
    public Optional<ProductoResumen> porCodigo(ContextoSucursal ctx, String codigo) {
        return jdbc.sql(SELECT_RESUMEN + " WHERE p.activo AND (p.codigo_barras = :cod OR upper(p.sku) = upper(:cod))")
                .param("sid", ctx.sucursalId()).param("dias", diasAlerta).param("cod", codigo.trim())
                .query((rs, n) -> mapearResumen(rs)).optional();
    }

    public ProductoDetalle detalle(ContextoSucursal ctx, long productoId) {
        ProductoResumen resumen = jdbc.sql(SELECT_RESUMEN + " WHERE p.id = :pid")
                .param("sid", ctx.sucursalId()).param("dias", diasAlerta).param("pid", productoId)
                .query((rs, n) -> mapearResumen(rs)).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Producto no encontrado."));

        boolean verCostos = ctx.rol().esSupervisor();

        record Extra(Long categoriaId, Long laboratorioId, BigDecimal costoReferencia, String ubicacion) {
        }
        Extra extra = jdbc.sql("""
                SELECT p.categoria_id, p.laboratorio_id, p.costo_referencia, i.ubicacion
                FROM productos p LEFT JOIN inventario_sucursal i ON i.producto_id = p.id AND i.sucursal_id = :sid
                WHERE p.id = :pid""")
                .param("sid", ctx.sucursalId()).param("pid", productoId)
                .query(Extra.class).single();

        List<LoteInfo> lotes = jdbc.sql("""
                SELECT id, numero_lote, fecha_vencimiento, cantidad, costo_unitario,
                       (fecha_vencimiento - CURRENT_DATE) AS dias_para_vencer
                FROM lotes WHERE producto_id = :pid AND sucursal_id = :sid AND cantidad > 0
                ORDER BY fecha_vencimiento, id""")
                .param("pid", productoId).param("sid", ctx.sucursalId())
                .query((rs, n) -> new LoteInfo(rs.getLong("id"), rs.getString("numero_lote"),
                        rs.getDate("fecha_vencimiento").toLocalDate(), rs.getInt("cantidad"),
                        verCostos ? rs.getBigDecimal("costo_unitario") : null, rs.getLong("dias_para_vencer")))
                .list();

        return new ProductoDetalle(resumen, extra.categoriaId(), extra.laboratorioId(),
                verCostos ? extra.costoReferencia() : null, extra.ubicacion(), lotes,
                existencias(ctx, productoId));
    }

    /** Existencias por sucursal (solo cantidades): permite orientar al cliente a otra sucursal. */
    public List<ExistenciaSucursal> existencias(ContextoSucursal ctx, long productoId) {
        return jdbc.sql("""
                SELECT s.id, s.codigo, s.nombre, COALESCE(i.existencia, 0) AS existencia
                FROM sucursales s
                LEFT JOIN inventario_sucursal i ON i.sucursal_id = s.id AND i.producto_id = :pid
                WHERE s.activa ORDER BY (s.id = :sid) DESC, s.nombre""")
                .param("pid", productoId).param("sid", ctx.sucursalId())
                .query((rs, n) -> new ExistenciaSucursal(rs.getLong("id"), rs.getString("codigo"),
                        rs.getString("nombre"), rs.getInt("existencia"), rs.getLong("id") == ctx.sucursalId()))
                .list();
    }

    public ResumenAlertas resumenAlertas(ContextoSucursal ctx) {
        return jdbc.sql("WITH base AS (" + SELECT_RESUMEN + " WHERE p.activo) " + """
                SELECT COUNT(*) FILTER (WHERE stock_local = 0) AS agotados,
                       COUNT(*) FILTER (WHERE stock_local > 0 AND stock_local <= stock_minimo) AS stock_bajo,
                       COUNT(*) FILTER (WHERE proximo_vencimiento <= CURRENT_DATE + :dias) AS por_vencer,
                       COUNT(*) FILTER (WHERE vencidos > 0) AS vencidos
                FROM base""")
                .param("sid", ctx.sucursalId()).param("dias", diasAlerta)
                .query((rs, n) -> new ResumenAlertas(rs.getInt("agotados"), rs.getInt("stock_bajo"),
                        rs.getInt("por_vencer"), rs.getInt("vencidos"), diasAlerta))
                .single();
    }

    public List<Opcion> categorias() {
        return jdbc.sql("SELECT id, nombre FROM categorias ORDER BY nombre").query(Opcion.class).list();
    }

    public List<Opcion> laboratorios() {
        return jdbc.sql("SELECT id, nombre FROM laboratorios ORDER BY nombre").query(Opcion.class).list();
    }

    @Transactional
    public long crear(ContextoSucursal ctx, ProductoRequest r) {
        long id = jdbc.sql("""
                INSERT INTO productos (sku, codigo_barras, nombre_comercial, principio_activo, concentracion,
                    forma_farmaceutica, presentacion, categoria_id, laboratorio_id, precio_venta, costo_referencia,
                    impuesto_pct, requiere_receta, controlado, stock_minimo)
                VALUES (:sku, :barras, :nombre, :activo, :conc, :forma, :pres, :cat, :lab, :precio, :costo,
                    :imp, :receta, :controlado, :minimo)
                RETURNING id""")
                .params(parametros(r)).query(Long.class).single();
        // El producto nace con existencia 0 en todas las sucursales.
        jdbc.sql("INSERT INTO inventario_sucursal (sucursal_id, producto_id) SELECT id, :pid FROM sucursales")
                .param("pid", id).update();
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(),
                "PRODUCTO_CREADO", "producto", id, Map.of("sku", r.sku()));
        return id;
    }

    @Transactional
    public void actualizar(ContextoSucursal ctx, long id, ProductoRequest r) {
        Map<String, Object> params = parametros(r);
        params.put("id", id);
        int n = jdbc.sql("""
                UPDATE productos SET sku = :sku, codigo_barras = :barras, nombre_comercial = :nombre,
                    principio_activo = :activo, concentracion = :conc, forma_farmaceutica = :forma,
                    presentacion = :pres, categoria_id = :cat, laboratorio_id = :lab, precio_venta = :precio,
                    costo_referencia = :costo, impuesto_pct = :imp, requiere_receta = :receta,
                    controlado = :controlado, stock_minimo = :minimo
                WHERE id = :id""")
                .params(params).update();
        if (n == 0) {
            throw NegocioException.noEncontrado("Producto no encontrado.");
        }
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(),
                "PRODUCTO_ACTUALIZADO", "producto", id, Map.of("sku", r.sku(), "precioVenta", r.precioVenta()));
    }

    private static Map<String, Object> parametros(ProductoRequest r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sku", r.sku().trim().toUpperCase());
        m.put("barras", r.codigoBarras() == null || r.codigoBarras().isBlank() ? null : r.codigoBarras().trim());
        m.put("nombre", r.nombreComercial().trim());
        m.put("activo", r.principioActivo());
        m.put("conc", r.concentracion());
        m.put("forma", r.formaFarmaceutica());
        m.put("pres", r.presentacion());
        m.put("cat", r.categoriaId());
        m.put("lab", r.laboratorioId());
        m.put("precio", r.precioVenta());
        m.put("costo", r.costoReferencia());
        m.put("imp", r.impuestoPct());
        m.put("receta", r.requiereReceta());
        m.put("controlado", r.controlado());
        m.put("minimo", r.stockMinimo());
        return m;
    }

    private ProductoResumen mapearResumen(ResultSet rs) throws SQLException {
        int stockLocal = rs.getInt("stock_local");
        int stockMinimo = rs.getInt("stock_minimo");
        Date pv = rs.getDate("proximo_vencimiento");
        LocalDate proximo = pv == null ? null : pv.toLocalDate();
        List<Alerta> alertas = new ArrayList<>(2);
        if (stockLocal == 0) {
            alertas.add(Alerta.AGOTADO);
        } else if (stockLocal <= stockMinimo) {
            alertas.add(Alerta.STOCK_BAJO);
        }
        if (proximo != null && !proximo.isAfter(LocalDate.now().plusDays(diasAlerta))) {
            alertas.add(Alerta.POR_VENCER);
        }
        if (rs.getInt("vencidos") > 0) {
            alertas.add(Alerta.VENCIDO);
        }
        return new ProductoResumen(rs.getLong("id"), rs.getString("sku"), rs.getString("codigo_barras"),
                rs.getString("nombre_comercial"), rs.getString("principio_activo"), rs.getString("concentracion"),
                rs.getString("forma_farmaceutica"), rs.getString("presentacion"), rs.getString("categoria"),
                rs.getString("laboratorio"), rs.getBigDecimal("precio_venta"), rs.getBigDecimal("impuesto_pct"),
                rs.getBoolean("requiere_receta"), rs.getBoolean("controlado"), stockLocal, stockMinimo,
                rs.getInt("stock_otras"), proximo, alertas);
    }

    private static String escaparLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
