package com.farmacia.pos.venta;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.common.Dinero;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.seguridad.ContextoSucursal;
import com.farmacia.pos.venta.VentaDtos.DevolucionRegistrada;
import com.farmacia.pos.venta.VentaDtos.ItemVenta;
import com.farmacia.pos.venta.VentaDtos.LineaDevuelta;
import com.farmacia.pos.venta.VentaDtos.LineaVenta;
import com.farmacia.pos.venta.VentaDtos.LoteVendido;
import com.farmacia.pos.venta.VentaDtos.MetodoPago;
import com.farmacia.pos.venta.VentaDtos.PagoRegistrado;
import com.farmacia.pos.venta.VentaDtos.PagoVenta;
import com.farmacia.pos.venta.VentaDtos.RegistrarVentaRequest;
import com.farmacia.pos.venta.VentaDtos.TipoDocumento;
import com.farmacia.pos.venta.VentaDtos.Venta;
import com.farmacia.pos.venta.VentaDtos.VentaResumen;

/**
 * Registro de ventas como UNA transacción atómica:
 * turno abierto → bloqueo de inventario (orden por producto, evita deadlocks) → validación de stock,
 * receta y pagos → asignación FEFO de lotes → correlativo → venta + detalle + pagos → descuento de
 * lotes e inventario → auditoría. Cualquier fallo revierte todo.
 */
@Service
public class VentaService {

    private final JdbcClient jdbc;
    private final AuditoriaService auditoria;
    private final BigDecimal descuentoMaxPct;

    public VentaService(JdbcClient jdbc, AuditoriaService auditoria,
                        @Value("${app.ventas.descuento-max-pct:15}") BigDecimal descuentoMaxPct) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
        this.descuentoMaxPct = descuentoMaxPct;
    }

    private record ProductoVenta(long id, String nombreComercial, BigDecimal precioVenta, BigDecimal impuestoPct,
                                 boolean requiereReceta, boolean activo) {
    }

    private record LoteDisponible(long id, int cantidad, BigDecimal costoUnitario) {
    }

    private record ItemConsolidado(long productoId, int cantidad, BigDecimal descuentoPct, String numeroReceta) {
    }

    @Transactional
    public Venta registrar(ContextoSucursal ctx, RegistrarVentaRequest req) {
        // 1) Idempotencia: un reintento del mismo cobro devuelve la venta ya registrada.
        Optional<long[]> previa = jdbc.sql("SELECT id, usuario_id FROM ventas WHERE clave_idempotencia = :k")
                .param("k", req.claveIdempotencia())
                .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2)}).optional();
        if (previa.isPresent()) {
            if (previa.get()[1] != ctx.usuarioId()) {
                throw NegocioException.conflicto("CLAVE_DUPLICADA", "La clave de idempotencia ya fue utilizada.");
            }
            return obtener(ctx, previa.get()[0]);
        }

        // 2) Turno abierto del cajero en esta sucursal (FOR SHARE impide cerrarlo durante la venta).
        long turnoId = jdbc.sql("""
                SELECT id FROM cajas_turnos
                WHERE usuario_id = :uid AND sucursal_id = :sid AND estado = 'ABIERTO' FOR SHARE""")
                .param("uid", ctx.usuarioId()).param("sid", ctx.sucursalId())
                .query(Long.class).optional()
                .orElseThrow(() -> NegocioException.conflicto("TURNO_REQUERIDO",
                        "Debe abrir un turno de caja en esta sucursal antes de vender."));

        // 3) Consolidar ítems por producto (orden ascendente por id para bloqueos consistentes).
        Map<Long, ItemConsolidado> items = consolidar(req.items());

        // 4) Bloquear filas de inventario de todos los productos involucrados.
        Map<Long, Integer> existencias = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT producto_id, existencia FROM inventario_sucursal
                WHERE sucursal_id = :sid AND producto_id IN (:ids)
                ORDER BY producto_id FOR UPDATE""")
                .param("sid", ctx.sucursalId()).param("ids", items.keySet())
                .query((rs, n) -> existencias.put(rs.getLong(1), rs.getInt(2))).list();

        Map<Long, ProductoVenta> productos = jdbc.sql("""
                SELECT id, nombre_comercial, precio_venta, impuesto_pct, requiere_receta, activo
                FROM productos WHERE id IN (:ids)""")
                .param("ids", items.keySet())
                .query(ProductoVenta.class).list().stream()
                .collect(Collectors.toMap(ProductoVenta::id, p -> p));

        // 5) Validaciones de negocio por ítem.
        List<String> faltantes = new ArrayList<>();
        for (ItemConsolidado it : items.values()) {
            ProductoVenta p = productos.get(it.productoId());
            if (p == null || !p.activo()) {
                throw NegocioException.invalido("PRODUCTO_INVALIDO", "Producto " + it.productoId() + " no disponible.");
            }
            if (p.requiereReceta() && (it.numeroReceta() == null || it.numeroReceta().isBlank())) {
                throw NegocioException.invalido("RECETA_REQUERIDA",
                        p.nombreComercial() + " requiere número de receta médica.");
            }
            if (it.descuentoPct().compareTo(descuentoMaxPct) > 0) {
                throw NegocioException.invalido("DESCUENTO_EXCEDIDO",
                        "El descuento máximo permitido es " + descuentoMaxPct + " %.");
            }
            if (existencias.getOrDefault(it.productoId(), 0) < it.cantidad()) {
                faltantes.add(p.nombreComercial() + " (disponible " + existencias.getOrDefault(it.productoId(), 0) + ")");
            }
        }
        if (!faltantes.isEmpty()) {
            throw NegocioException.conflicto("STOCK_INSUFICIENTE", "Stock insuficiente: " + String.join(", ", faltantes));
        }

        // 6) Asignación FEFO de lotes no vencidos y cálculo de montos por fila de detalle.
        record FilaDetalle(long productoId, long loteId, int cantidad, BigDecimal precio, BigDecimal descuento,
                           BigDecimal impuesto, BigDecimal total, BigDecimal costo, String receta) {
        }
        List<FilaDetalle> filas = new ArrayList<>();
        for (ItemConsolidado it : items.values()) {
            ProductoVenta p = productos.get(it.productoId());
            List<LoteDisponible> lotes = jdbc.sql("""
                    SELECT id, cantidad, costo_unitario FROM lotes
                    WHERE sucursal_id = :sid AND producto_id = :pid AND cantidad > 0
                      AND fecha_vencimiento >= CURRENT_DATE
                    ORDER BY fecha_vencimiento, id FOR UPDATE""")
                    .param("sid", ctx.sucursalId()).param("pid", it.productoId())
                    .query(LoteDisponible.class).list();
            // Montos a nivel de línea (lo que ve el cliente); luego se reparten entre lotes y el
            // último lote absorbe el residuo de redondeo, de modo que la suma cuadra al centavo.
            BigDecimal brutoLinea = p.precioVenta().multiply(BigDecimal.valueOf(it.cantidad()));
            BigDecimal descLinea = Dinero.r2(brutoLinea.multiply(it.descuentoPct()).divide(Dinero.CIEN));
            BigDecimal totalLinea = brutoLinea.subtract(descLinea);
            BigDecimal impLinea = Dinero.impuestoIncluido(totalLinea, p.impuestoPct());

            List<int[]> asignacion = new ArrayList<>(); // [indice lote, cantidad]
            int pendiente = it.cantidad();
            for (int k = 0; k < lotes.size() && pendiente > 0; k++) {
                int toma = Math.min(pendiente, lotes.get(k).cantidad());
                asignacion.add(new int[] {k, toma});
                pendiente -= toma;
            }
            if (pendiente == 0) {
                BigDecimal descAcum = BigDecimal.ZERO;
                BigDecimal impAcum = BigDecimal.ZERO;
                BigDecimal totalAcum = BigDecimal.ZERO;
                for (int a = 0; a < asignacion.size(); a++) {
                    LoteDisponible lote = lotes.get(asignacion.get(a)[0]);
                    int toma = asignacion.get(a)[1];
                    BigDecimal desc;
                    BigDecimal imp;
                    BigDecimal tot;
                    if (a == asignacion.size() - 1) {
                        desc = descLinea.subtract(descAcum);
                        imp = impLinea.subtract(impAcum);
                        tot = totalLinea.subtract(totalAcum);
                    } else {
                        BigDecimal fraccion = BigDecimal.valueOf(toma)
                                .divide(BigDecimal.valueOf(it.cantidad()), 10, java.math.RoundingMode.HALF_UP);
                        desc = Dinero.r2(descLinea.multiply(fraccion));
                        imp = Dinero.r2(impLinea.multiply(fraccion));
                        tot = p.precioVenta().multiply(BigDecimal.valueOf(toma)).subtract(desc);
                    }
                    descAcum = descAcum.add(desc);
                    impAcum = impAcum.add(imp);
                    totalAcum = totalAcum.add(tot);
                    filas.add(new FilaDetalle(p.id(), lote.id(), toma, p.precioVenta(), desc, imp, tot,
                            lote.costoUnitario(), blankANull(it.numeroReceta())));
                }
            }
            if (pendiente > 0) {
                throw NegocioException.conflicto("STOCK_INSUFICIENTE",
                        "Stock vigente insuficiente de " + p.nombreComercial() + " (hay lotes vencidos que no se pueden vender).");
            }
        }

        BigDecimal total = filas.stream().map(FilaDetalle::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal impuesto = filas.stream().map(FilaDetalle::impuesto).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal descuento = filas.stream().map(FilaDetalle::descuento).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal subtotal = total.subtract(impuesto);

        // 7) Pagos: lo no-efectivo no puede exceder el total; el efectivo cubre el resto y genera cambio.
        List<PagoRegistrado> pagos = aplicarPagos(req.pagos(), total);

        // 8) Correlativo por sucursal y tipo de documento (fila bloqueada por el UPDATE).
        TipoDocumento tipo = req.tipoDocumento() == null ? TipoDocumento.TICKET : req.tipoDocumento();
        String numero = siguienteNumero(ctx.sucursalId(), tipo);

        long ventaId = jdbc.sql("""
                INSERT INTO ventas (sucursal_id, turno_id, usuario_id, numero, tipo_documento, cliente_nombre,
                    cliente_documento, subtotal, impuesto, descuento, total, clave_idempotencia)
                VALUES (:sid, :turno, :uid, :num, :tipo, :cli, :doc, :sub, :imp, :desc, :total, :clave)
                RETURNING id""")
                .param("sid", ctx.sucursalId()).param("turno", turnoId).param("uid", ctx.usuarioId())
                .param("num", numero).param("tipo", tipo.name())
                .param("cli", blankANull(req.clienteNombre())).param("doc", blankANull(req.clienteDocumento()))
                .param("sub", subtotal).param("imp", impuesto).param("desc", descuento).param("total", total)
                .param("clave", req.claveIdempotencia())
                .query(Long.class).single();

        for (FilaDetalle f : filas) {
            jdbc.sql("""
                    INSERT INTO detalle_venta (venta_id, producto_id, lote_id, cantidad, precio_unitario, descuento,
                        impuesto, total, costo_unitario, numero_receta)
                    VALUES (:v, :p, :l, :c, :precio, :desc, :imp, :total, :costo, :receta)""")
                    .param("v", ventaId).param("p", f.productoId()).param("l", f.loteId()).param("c", f.cantidad())
                    .param("precio", f.precio()).param("desc", f.descuento()).param("imp", f.impuesto())
                    .param("total", f.total()).param("costo", f.costo()).param("receta", f.receta())
                    .update();
            jdbc.sql("UPDATE lotes SET cantidad = cantidad - :c WHERE id = :id")
                    .param("c", f.cantidad()).param("id", f.loteId()).update();
        }
        for (ItemConsolidado it : items.values()) {
            jdbc.sql("""
                    UPDATE inventario_sucursal SET existencia = existencia - :c, actualizado_en = now()
                    WHERE sucursal_id = :sid AND producto_id = :pid""")
                    .param("c", it.cantidad()).param("sid", ctx.sucursalId()).param("pid", it.productoId()).update();
        }
        for (PagoRegistrado p : pagos) {
            jdbc.sql("""
                    INSERT INTO pagos_venta (venta_id, metodo, monto, monto_recibido, cambio, referencia)
                    VALUES (:v, :m, :monto, :recibido, :cambio, :ref)""")
                    .param("v", ventaId).param("m", p.metodo().name()).param("monto", p.monto())
                    .param("recibido", p.montoRecibido()).param("cambio", p.cambio()).param("ref", p.referencia())
                    .update();
        }

        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "VENTA_REGISTRADA",
                "venta", ventaId, Map.of("numero", numero, "total", total, "items", items.size()));
        return obtener(ctx, ventaId);
    }

    private Map<Long, ItemConsolidado> consolidar(List<ItemVenta> entrada) {
        Map<Long, ItemConsolidado> items = new TreeMap<>();
        for (ItemVenta i : entrada) {
            BigDecimal desc = i.descuentoPct() == null ? BigDecimal.ZERO : i.descuentoPct();
            items.merge(i.productoId(), new ItemConsolidado(i.productoId(), i.cantidad(), desc, i.numeroReceta()),
                    (a, b) -> {
                        if (a.descuentoPct().compareTo(b.descuentoPct()) != 0) {
                            throw NegocioException.invalido("ITEM_DUPLICADO",
                                    "Un mismo producto no puede tener descuentos distintos en la venta.");
                        }
                        return new ItemConsolidado(a.productoId(), a.cantidad() + b.cantidad(), a.descuentoPct(),
                                a.numeroReceta() != null ? a.numeroReceta() : b.numeroReceta());
                    });
        }
        return items;
    }

    private List<PagoRegistrado> aplicarPagos(List<PagoVenta> entrada, BigDecimal total) {
        long efectivos = entrada.stream().filter(p -> p.metodo() == MetodoPago.EFECTIVO).count();
        if (efectivos > 1) {
            throw NegocioException.invalido("PAGO_INVALIDO", "Registre el efectivo en una sola línea de pago.");
        }
        BigDecimal noEfectivo = entrada.stream().filter(p -> p.metodo() != MetodoPago.EFECTIVO)
                .map(PagoVenta::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (noEfectivo.compareTo(total) > 0) {
            throw NegocioException.invalido("PAGO_EXCEDIDO",
                    "Los pagos con tarjeta/transferencia no pueden superar el total de la venta.");
        }
        BigDecimal porCubrir = total.subtract(noEfectivo);
        List<PagoRegistrado> pagos = new ArrayList<>();
        for (PagoVenta p : entrada) {
            if (p.metodo() == MetodoPago.EFECTIVO) {
                if (p.monto().compareTo(porCubrir) < 0) {
                    throw NegocioException.invalido("PAGO_INSUFICIENTE",
                            "El efectivo recibido no cubre el saldo de " + porCubrir + ".");
                }
                if (porCubrir.signum() == 0) {
                    throw NegocioException.invalido("PAGO_INVALIDO", "No hay saldo pendiente para cobrar en efectivo.");
                }
                pagos.add(new PagoRegistrado(MetodoPago.EFECTIVO, porCubrir, p.monto(), p.monto().subtract(porCubrir),
                        blankANull(p.referencia())));
                porCubrir = BigDecimal.ZERO;
            } else {
                pagos.add(new PagoRegistrado(p.metodo(), p.monto(), null, BigDecimal.ZERO, blankANull(p.referencia())));
            }
        }
        if (porCubrir.signum() > 0) {
            throw NegocioException.invalido("PAGO_INSUFICIENTE", "Los pagos no cubren el total de la venta.");
        }
        return pagos;
    }

    private String siguienteNumero(long sucursalId, TipoDocumento tipo) {
        jdbc.sql("""
                INSERT INTO correlativos (sucursal_id, tipo_documento) VALUES (:sid, :tipo)
                ON CONFLICT DO NOTHING""")
                .param("sid", sucursalId).param("tipo", tipo.name()).update();
        long n = jdbc.sql("""
                UPDATE correlativos SET siguiente = siguiente + 1
                WHERE sucursal_id = :sid AND tipo_documento = :tipo RETURNING siguiente - 1""")
                .param("sid", sucursalId).param("tipo", tipo.name()).query(Long.class).single();
        String codigo = jdbc.sql("SELECT codigo FROM sucursales WHERE id = :id").param("id", sucursalId)
                .query(String.class).single();
        String prefijo = switch (tipo) {
            case TICKET -> "T";
            case FACTURA -> "F";
            case CREDITO_FISCAL -> "CF";
        };
        return "%s-%s-%08d".formatted(codigo, prefijo, n);
    }

    // ---------------------------------------------------------------------
    // Anulación
    // ---------------------------------------------------------------------
    @Transactional
    public Venta anular(ContextoSucursal ctx, long ventaId, String motivo) {
        if (!ctx.rol().esSupervisor()) {
            throw NegocioException.prohibido("Solo un encargado o administrador puede anular ventas.");
        }
        record Estado(String estado, String turnoEstado) {
        }
        Estado e = jdbc.sql("""
                SELECT v.estado, t.estado AS turno_estado FROM ventas v
                JOIN cajas_turnos t ON t.id = v.turno_id
                WHERE v.id = :id AND v.sucursal_id = :sid FOR UPDATE OF v""")
                .param("id", ventaId).param("sid", ctx.sucursalId())
                .query(Estado.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Venta no encontrada en esta sucursal."));
        if (!"COMPLETADA".equals(e.estado())) {
            throw NegocioException.conflicto("VENTA_YA_ANULADA", "La venta ya está anulada.");
        }
        if (!"ABIERTO".equals(e.turnoEstado())) {
            throw NegocioException.conflicto("TURNO_CERRADO",
                    "No se puede anular una venta de un turno ya cerrado (registre una devolución).");
        }
        boolean conDevoluciones = jdbc.sql("SELECT EXISTS (SELECT 1 FROM devoluciones WHERE venta_id = :id)")
                .param("id", ventaId).query(Boolean.class).single();
        if (conDevoluciones) {
            throw NegocioException.conflicto("VENTA_CON_DEVOLUCIONES",
                    "La venta tiene devoluciones registradas; devuelva el resto en lugar de anularla.");
        }

        // Bloquea inventario en orden y devuelve unidades a sus lotes de origen.
        List<long[]> detalle = jdbc.sql("""
                SELECT producto_id, lote_id, cantidad FROM detalle_venta WHERE venta_id = :id ORDER BY producto_id""")
                .param("id", ventaId)
                .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2), rs.getLong(3)}).list();
        List<Long> productosIds = detalle.stream().map(d -> d[0]).distinct().toList();
        jdbc.sql("""
                SELECT id FROM inventario_sucursal WHERE sucursal_id = :sid AND producto_id IN (:ids)
                ORDER BY producto_id FOR UPDATE""")
                .param("sid", ctx.sucursalId()).param("ids", productosIds).query(Long.class).list();
        for (long[] d : detalle) {
            jdbc.sql("UPDATE lotes SET cantidad = cantidad + :c WHERE id = :id")
                    .param("c", d[2]).param("id", d[1]).update();
            jdbc.sql("""
                    UPDATE inventario_sucursal SET existencia = existencia + :c, actualizado_en = now()
                    WHERE sucursal_id = :sid AND producto_id = :pid""")
                    .param("c", d[2]).param("sid", ctx.sucursalId()).param("pid", d[0]).update();
        }
        jdbc.sql("""
                UPDATE ventas SET estado = 'ANULADA', anulada_por = :uid, anulada_en = now(), motivo_anulacion = :m
                WHERE id = :id""")
                .param("uid", ctx.usuarioId()).param("m", motivo.trim()).param("id", ventaId).update();

        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "VENTA_ANULADA",
                "venta", ventaId, Map.of("motivo", motivo.trim()));
        return obtener(ctx, ventaId);
    }

    // ---------------------------------------------------------------------
    // Consultas
    // ---------------------------------------------------------------------
    public Venta obtener(ContextoSucursal ctx, long ventaId) {
        record Cabecera(long id, String numero, String tipoDocumento, String estado, long sucursalId, String sucursal,
                        long turnoId, String caja, long usuarioId, String cajero, String clienteNombre,
                        String clienteDocumento, BigDecimal subtotal, BigDecimal impuesto, BigDecimal descuento,
                        BigDecimal total, java.time.OffsetDateTime creadoEn, String motivoAnulacion,
                        java.time.OffsetDateTime anuladaEn) {
        }
        Cabecera c = jdbc.sql("""
                SELECT v.id, v.numero, v.tipo_documento, v.estado, v.sucursal_id, s.nombre AS sucursal, v.turno_id,
                       cj.nombre AS caja, v.usuario_id, u.nombre_completo AS cajero, v.cliente_nombre,
                       v.cliente_documento, v.subtotal, v.impuesto, v.descuento, v.total, v.creado_en,
                       v.motivo_anulacion, v.anulada_en
                FROM ventas v
                JOIN sucursales s ON s.id = v.sucursal_id
                JOIN usuarios u ON u.id = v.usuario_id
                JOIN cajas_turnos t ON t.id = v.turno_id
                JOIN cajas cj ON cj.id = t.caja_id
                WHERE v.id = :id AND v.sucursal_id = :sid""")
                .param("id", ventaId).param("sid", ctx.sucursalId())
                .query(Cabecera.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Venta no encontrada en esta sucursal."));
        if (!ctx.rol().esSupervisor() && c.usuarioId() != ctx.usuarioId()) {
            throw new NegocioException(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO", "Solo puede consultar sus propias ventas.");
        }

        record Fila(long productoId, String sku, String nombreComercial, String presentacion, int cantidad,
                    BigDecimal precioUnitario, BigDecimal descuento, BigDecimal impuesto, BigDecimal total,
                    String numeroReceta, String numeroLote, LocalDate fechaVencimiento) {
        }
        List<Fila> filas = jdbc.sql("""
                SELECT d.producto_id, p.sku, p.nombre_comercial, p.presentacion, d.cantidad, d.precio_unitario,
                       d.descuento, d.impuesto, d.total, d.numero_receta, l.numero_lote, l.fecha_vencimiento
                FROM detalle_venta d
                JOIN productos p ON p.id = d.producto_id
                LEFT JOIN lotes l ON l.id = d.lote_id
                WHERE d.venta_id = :id ORDER BY d.id""")
                .param("id", ventaId).query(Fila.class).list();

        Map<Long, Integer> devueltoPorProducto = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT dd.producto_id, SUM(dd.cantidad) FROM detalle_devolucion dd
                JOIN devoluciones dv ON dv.id = dd.devolucion_id
                WHERE dv.venta_id = :id GROUP BY dd.producto_id""")
                .param("id", ventaId)
                .query((rs, n) -> devueltoPorProducto.put(rs.getLong(1), rs.getInt(2))).list();

        // Agrupa filas por producto (una línea de ticket puede provenir de varios lotes).
        Map<Long, List<Fila>> porProducto = filas.stream()
                .collect(Collectors.groupingBy(Fila::productoId, LinkedHashMap::new, Collectors.toList()));
        List<LineaVenta> lineas = porProducto.values().stream().map(fs -> {
            Fila f0 = fs.get(0);
            return new LineaVenta(f0.productoId(), f0.sku(), f0.nombreComercial(), f0.presentacion(),
                    fs.stream().mapToInt(Fila::cantidad).sum(), f0.precioUnitario(),
                    fs.stream().map(Fila::descuento).reduce(BigDecimal.ZERO, BigDecimal::add),
                    fs.stream().map(Fila::impuesto).reduce(BigDecimal.ZERO, BigDecimal::add),
                    fs.stream().map(Fila::total).reduce(BigDecimal.ZERO, BigDecimal::add),
                    f0.numeroReceta(),
                    fs.stream().map(f -> new LoteVendido(f.numeroLote(), f.fechaVencimiento(), f.cantidad())).toList(),
                    devueltoPorProducto.getOrDefault(f0.productoId(), 0));
        }).toList();

        List<DevolucionRegistrada> devoluciones = devoluciones(ventaId);
        BigDecimal totalDevuelto = devoluciones.stream().map(DevolucionRegistrada::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<PagoRegistrado> pagos = jdbc.sql("""
                SELECT metodo, monto, monto_recibido, cambio, referencia FROM pagos_venta WHERE venta_id = :id ORDER BY id""")
                .param("id", ventaId).query(PagoRegistrado.class).list();
        BigDecimal cambio = pagos.stream().map(PagoRegistrado::cambio).reduce(BigDecimal.ZERO, BigDecimal::add);

        return new Venta(c.id(), c.numero(), TipoDocumento.valueOf(c.tipoDocumento()), c.estado(), c.sucursalId(),
                c.sucursal(), c.turnoId(), c.caja(), c.cajero(), c.clienteNombre(), c.clienteDocumento(), c.subtotal(),
                c.impuesto(), c.descuento(), c.total(), cambio, c.creadoEn(), c.motivoAnulacion(), c.anuladaEn(),
                lineas, pagos, totalDevuelto, devoluciones);
    }

    /** Devoluciones de una venta, con sus líneas agrupadas por producto. */
    List<DevolucionRegistrada> devoluciones(long ventaId) {
        record Cab(long id, String numero, java.time.OffsetDateTime creadoEn, String usuario, String motivo,
                   String metodoReembolso, String referencia, BigDecimal total, BigDecimal impuesto) {
        }
        List<Cab> cabs = jdbc.sql("""
                SELECT d.id, d.numero, d.creado_en, u.nombre_completo AS usuario, d.motivo, d.metodo_reembolso,
                       d.referencia, d.total, d.impuesto
                FROM devoluciones d JOIN usuarios u ON u.id = d.usuario_id
                WHERE d.venta_id = :id ORDER BY d.id""")
                .param("id", ventaId).query(Cab.class).list();
        if (cabs.isEmpty()) {
            return List.of();
        }
        Map<Long, List<LineaDevuelta>> lineas = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT dd.devolucion_id, dd.producto_id, p.nombre_comercial, SUM(dd.cantidad), SUM(dd.total), dd.reintegrado
                FROM detalle_devolucion dd JOIN devoluciones d ON d.id = dd.devolucion_id
                JOIN productos p ON p.id = dd.producto_id
                WHERE d.venta_id = :id
                GROUP BY dd.devolucion_id, dd.producto_id, p.nombre_comercial, dd.reintegrado
                ORDER BY dd.devolucion_id, p.nombre_comercial""")
                .param("id", ventaId)
                .query((rs, n) -> lineas.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                        .add(new LineaDevuelta(rs.getLong(2), rs.getString(3), rs.getInt(4), rs.getBigDecimal(5),
                                rs.getBoolean(6))))
                .list();
        return cabs.stream().map(c -> new DevolucionRegistrada(c.id(), c.numero(), c.creadoEn(), c.usuario(), c.motivo(),
                MetodoPago.valueOf(c.metodoReembolso()), c.referencia(), c.total(), c.impuesto(),
                lineas.getOrDefault(c.id(), List.of()))).toList();
    }

    /** Ventas del día (zona de la app) en la sucursal activa; el cajero solo ve las suyas. */
    public List<VentaResumen> listar(ContextoSucursal ctx, LocalDate fecha, Long turnoId, String zona) {
        StringBuilder sql = new StringBuilder("""
                SELECT v.id, v.numero, v.tipo_documento, v.estado, u.nombre_completo AS cajero, v.cliente_nombre,
                       v.total,
                       (SELECT COALESCE(SUM(d.cantidad), 0) FROM detalle_venta d WHERE d.venta_id = v.id) AS articulos,
                       (SELECT string_agg(DISTINCT pv.metodo, ', ') FROM pagos_venta pv WHERE pv.venta_id = v.id) AS metodos,
                       v.creado_en,
                       (SELECT COALESCE(SUM(dv.total), 0) FROM devoluciones dv WHERE dv.venta_id = v.id) AS total_devuelto
                FROM ventas v JOIN usuarios u ON u.id = v.usuario_id
                WHERE v.sucursal_id = :sid""");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sid", ctx.sucursalId());
        if (turnoId != null) {
            sql.append(" AND v.turno_id = :turno");
            params.put("turno", turnoId);
        } else {
            sql.append(" AND (v.creado_en AT TIME ZONE :zona)::date = :fecha");
            params.put("zona", zona);
            params.put("fecha", fecha);
        }
        if (!ctx.rol().esSupervisor()) {
            sql.append(" AND v.usuario_id = :uid");
            params.put("uid", ctx.usuarioId());
        }
        sql.append(" ORDER BY v.creado_en DESC LIMIT 500");
        return jdbc.sql(sql.toString()).params(params).query(VentaResumen.class).list();
    }

    private static String blankANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
