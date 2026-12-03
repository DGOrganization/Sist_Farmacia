package com.farmacia.pos.transferencia;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.seguridad.ContextoSucursal;
import com.farmacia.pos.transferencia.TransferenciaDtos.CrearTransferenciaRequest;
import com.farmacia.pos.transferencia.TransferenciaDtos.EnviarRequest;
import com.farmacia.pos.transferencia.TransferenciaDtos.ItemEnvio;
import com.farmacia.pos.transferencia.TransferenciaDtos.ItemTransferencia;
import com.farmacia.pos.transferencia.TransferenciaDtos.LineaTransferencia;
import com.farmacia.pos.transferencia.TransferenciaDtos.LoteTransferido;
import com.farmacia.pos.transferencia.TransferenciaDtos.Transferencia;
import com.farmacia.pos.transferencia.TransferenciaDtos.TransferenciaResumen;

/**
 * Transferencias entre sucursales: SOLICITADA → ENVIADA → RECIBIDA (o CANCELADA si aún no se envió).
 * <ul>
 *   <li>Enviar (solo desde el ORIGEN): descuenta stock por FEFO y "congela" los lotes que viajan.</li>
 *   <li>Recibir (solo en el DESTINO): ingresa esos mismos lotes (número y vencimiento) al inventario destino.</li>
 * </ul>
 * Mientras está ENVIADA, la mercadería está "en tránsito": no figura en ninguna sucursal.
 */
@Service
public class TransferenciaService {

    private final JdbcClient jdbc;
    private final AuditoriaService auditoria;

    public TransferenciaService(JdbcClient jdbc, AuditoriaService auditoria) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
    }

    private record Cabecera(long id, String numero, String estado, long sucursalOrigenId, long sucursalDestinoId) {
    }

    @Transactional
    public Transferencia crear(ContextoSucursal ctx, CrearTransferenciaRequest req) {
        exigirSupervisor(ctx);
        long origen = req.sucursalOrigenId();
        long destino = req.sucursalDestinoId();
        if (origen == destino) {
            throw NegocioException.invalido("SUCURSALES_IGUALES", "Origen y destino deben ser distintos.");
        }
        if (ctx.sucursalId() != origen && ctx.sucursalId() != destino) {
            throw NegocioException.prohibido("La sucursal activa debe ser el origen o el destino de la transferencia.");
        }
        int activas = jdbc.sql("SELECT COUNT(*) FROM sucursales WHERE id IN (:o, :d) AND activa")
                .param("o", origen).param("d", destino).query(Integer.class).single();
        if (activas != 2) {
            throw NegocioException.invalido("SUCURSAL_INVALIDA", "Sucursal de origen o destino inválida.");
        }

        Map<Long, Integer> items = new TreeMap<>();
        for (ItemTransferencia it : req.items()) {
            items.merge(it.productoId(), it.cantidad(), Integer::sum);
        }
        int existentes = jdbc.sql("SELECT COUNT(*) FROM productos WHERE id IN (:ids) AND activo")
                .param("ids", items.keySet()).query(Integer.class).single();
        if (existentes != items.size()) {
            throw NegocioException.invalido("PRODUCTO_INVALIDO", "Hay productos inexistentes o inactivos.");
        }

        String numero = siguienteNumero(ctx.sucursalId());
        long id = jdbc.sql("""
                INSERT INTO transferencias_sucursal (numero, sucursal_origen_id, sucursal_destino_id, observaciones,
                    solicitado_por)
                VALUES (:num, :o, :d, :obs, :uid) RETURNING id""")
                .param("num", numero).param("o", origen).param("d", destino)
                .param("obs", req.observaciones() == null || req.observaciones().isBlank() ? null : req.observaciones().trim())
                .param("uid", ctx.usuarioId())
                .query(Long.class).single();
        items.forEach((pid, cant) -> jdbc.sql("""
                INSERT INTO detalle_transferencia (transferencia_id, producto_id, cantidad_solicitada)
                VALUES (:t, :p, :c)""").param("t", id).param("p", pid).param("c", cant).update());

        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "TRANSFERENCIA_CREADA",
                "transferencia", id, Map.of("numero", numero, "origen", origen, "destino", destino));
        return obtener(ctx, id);
    }

    @Transactional
    public Transferencia enviar(ContextoSucursal ctx, long id, EnviarRequest req) {
        exigirSupervisor(ctx);
        Cabecera c = bloquear(id);
        if (ctx.sucursalId() != c.sucursalOrigenId()) {
            throw NegocioException.prohibido("Solo la sucursal de origen puede enviar la transferencia.");
        }
        exigirEstado(c, "SOLICITADA");

        record Det(long id, long productoId, int cantidadSolicitada) {
        }
        List<Det> detalles = jdbc.sql("""
                SELECT id, producto_id, cantidad_solicitada FROM detalle_transferencia
                WHERE transferencia_id = :t ORDER BY producto_id""")
                .param("t", id).query(Det.class).list();

        Map<Long, Integer> aEnviar = new HashMap<>();
        detalles.forEach(d -> aEnviar.put(d.productoId(), d.cantidadSolicitada()));
        if (req != null && req.items() != null) {
            for (ItemEnvio ie : req.items()) {
                if (!aEnviar.containsKey(ie.productoId())) {
                    throw NegocioException.invalido("PRODUCTO_INVALIDO", "El producto " + ie.productoId() + " no está en la solicitud.");
                }
                aEnviar.put(ie.productoId(), ie.cantidad());
            }
        }
        if (aEnviar.values().stream().allMatch(v -> v == 0)) {
            throw NegocioException.invalido("ENVIO_VACIO", "Debe enviar al menos una unidad (o cancele la transferencia).");
        }

        // Bloqueo ordenado del inventario de origen (mismo orden que las ventas → sin deadlocks).
        List<Long> ids = detalles.stream().map(Det::productoId).toList();
        Map<Long, Integer> existencias = new HashMap<>();
        jdbc.sql("""
                SELECT producto_id, existencia FROM inventario_sucursal
                WHERE sucursal_id = :s AND producto_id IN (:ids) ORDER BY producto_id FOR UPDATE""")
                .param("s", c.sucursalOrigenId()).param("ids", ids)
                .query((rs, n) -> existencias.put(rs.getLong(1), rs.getInt(2))).list();

        record Lote(long id, String numeroLote, LocalDate fechaVencimiento, int cantidad, BigDecimal costoUnitario) {
        }
        List<String> faltantes = new ArrayList<>();
        for (Det d : detalles) {
            int cantidad = aEnviar.get(d.productoId());
            if (cantidad > d.cantidadSolicitada()) {
                throw NegocioException.invalido("CANTIDAD_EXCEDIDA", "No puede enviar más de lo solicitado.");
            }
            jdbc.sql("UPDATE detalle_transferencia SET cantidad_enviada = :c WHERE id = :id")
                    .param("c", cantidad).param("id", d.id()).update();
            if (cantidad == 0) {
                continue;
            }
            if (existencias.getOrDefault(d.productoId(), 0) < cantidad) {
                faltantes.add("producto " + d.productoId() + " (disponible " + existencias.getOrDefault(d.productoId(), 0) + ")");
                continue;
            }
            List<Lote> lotes = jdbc.sql("""
                    SELECT id, numero_lote, fecha_vencimiento, cantidad, costo_unitario FROM lotes
                    WHERE sucursal_id = :s AND producto_id = :p AND cantidad > 0 AND fecha_vencimiento >= CURRENT_DATE
                    ORDER BY fecha_vencimiento, id FOR UPDATE""")
                    .param("s", c.sucursalOrigenId()).param("p", d.productoId())
                    .query(Lote.class).list();
            int pendiente = cantidad;
            for (Lote l : lotes) {
                if (pendiente == 0) {
                    break;
                }
                int toma = Math.min(pendiente, l.cantidad());
                jdbc.sql("UPDATE lotes SET cantidad = cantidad - :c WHERE id = :id").param("c", toma).param("id", l.id()).update();
                jdbc.sql("""
                        INSERT INTO detalle_transferencia_lote (detalle_id, lote_origen_id, numero_lote, fecha_vencimiento,
                            cantidad, costo_unitario)
                        VALUES (:d, :l, :num, :venc, :c, :costo)""")
                        .param("d", d.id()).param("l", l.id()).param("num", l.numeroLote())
                        .param("venc", l.fechaVencimiento()).param("c", toma).param("costo", l.costoUnitario())
                        .update();
                pendiente -= toma;
            }
            if (pendiente > 0) {
                faltantes.add("producto " + d.productoId() + " (lotes vigentes insuficientes)");
                continue;
            }
            jdbc.sql("""
                    UPDATE inventario_sucursal SET existencia = existencia - :c, actualizado_en = now()
                    WHERE sucursal_id = :s AND producto_id = :p""")
                    .param("c", cantidad).param("s", c.sucursalOrigenId()).param("p", d.productoId()).update();
        }
        if (!faltantes.isEmpty()) {
            // La excepción revierte toda la transacción (incluidos los lotes ya descontados).
            throw NegocioException.conflicto("STOCK_INSUFICIENTE", "Stock insuficiente en origen: " + String.join(", ", faltantes));
        }

        jdbc.sql("UPDATE transferencias_sucursal SET estado = 'ENVIADA', enviado_por = :u, enviado_en = now() WHERE id = :id")
                .param("u", ctx.usuarioId()).param("id", id).update();
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "TRANSFERENCIA_ENVIADA",
                "transferencia", id, Map.of("numero", c.numero()));
        return obtener(ctx, id);
    }

    @Transactional
    public Transferencia recibir(ContextoSucursal ctx, long id) {
        exigirSupervisor(ctx);
        Cabecera c = bloquear(id);
        if (ctx.sucursalId() != c.sucursalDestinoId()) {
            throw NegocioException.prohibido("Solo la sucursal de destino puede recibir la transferencia.");
        }
        exigirEstado(c, "ENVIADA");

        record LoteEnvio(long productoId, String numeroLote, LocalDate fechaVencimiento, int cantidad,
                         BigDecimal costoUnitario) {
        }
        List<LoteEnvio> lotes = jdbc.sql("""
                SELECT d.producto_id, l.numero_lote, l.fecha_vencimiento, l.cantidad, l.costo_unitario
                FROM detalle_transferencia_lote l JOIN detalle_transferencia d ON d.id = l.detalle_id
                WHERE d.transferencia_id = :t ORDER BY d.producto_id, l.id""")
                .param("t", id).query(LoteEnvio.class).list();
        List<Long> productos = lotes.stream().map(LoteEnvio::productoId).distinct().toList();

        long destino = c.sucursalDestinoId();
        for (Long pid : productos) {
            jdbc.sql("""
                    INSERT INTO inventario_sucursal (sucursal_id, producto_id) VALUES (:s, :p)
                    ON CONFLICT (sucursal_id, producto_id) DO NOTHING""")
                    .param("s", destino).param("p", pid).update();
        }
        jdbc.sql("""
                SELECT id FROM inventario_sucursal WHERE sucursal_id = :s AND producto_id IN (:ids)
                ORDER BY producto_id FOR UPDATE""")
                .param("s", destino).param("ids", productos).query(Long.class).list();

        for (LoteEnvio l : lotes) {
            LocalDate vencExistente = jdbc.sql("""
                    SELECT fecha_vencimiento FROM lotes WHERE sucursal_id = :s AND producto_id = :p AND numero_lote = :n""")
                    .param("s", destino).param("p", l.productoId()).param("n", l.numeroLote())
                    .query(LocalDate.class).optional().orElse(null);
            // Si el número de lote ya existe en destino con otro vencimiento, se distingue con sufijo.
            String numero = vencExistente != null && !vencExistente.equals(l.fechaVencimiento())
                    ? l.numeroLote() + "-T" + id : l.numeroLote();
            jdbc.sql("""
                    INSERT INTO lotes (sucursal_id, producto_id, numero_lote, fecha_vencimiento, cantidad, costo_unitario)
                    VALUES (:s, :p, :n, :v, :c, :costo)
                    ON CONFLICT (sucursal_id, producto_id, numero_lote) DO UPDATE SET cantidad = lotes.cantidad + EXCLUDED.cantidad""")
                    .param("s", destino).param("p", l.productoId()).param("n", numero).param("v", l.fechaVencimiento())
                    .param("c", l.cantidad()).param("costo", l.costoUnitario()).update();
            jdbc.sql("""
                    UPDATE inventario_sucursal SET existencia = existencia + :c, actualizado_en = now()
                    WHERE sucursal_id = :s AND producto_id = :p""")
                    .param("c", l.cantidad()).param("s", destino).param("p", l.productoId()).update();
        }

        jdbc.sql("UPDATE transferencias_sucursal SET estado = 'RECIBIDA', recibido_por = :u, recibido_en = now() WHERE id = :id")
                .param("u", ctx.usuarioId()).param("id", id).update();
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "TRANSFERENCIA_RECIBIDA",
                "transferencia", id, Map.of("numero", c.numero()));
        return obtener(ctx, id);
    }

    @Transactional
    public Transferencia cancelar(ContextoSucursal ctx, long id) {
        exigirSupervisor(ctx);
        Cabecera c = bloquear(id);
        if (ctx.sucursalId() != c.sucursalOrigenId() && ctx.sucursalId() != c.sucursalDestinoId()) {
            throw NegocioException.prohibido("La transferencia no involucra a la sucursal activa.");
        }
        exigirEstado(c, "SOLICITADA");
        jdbc.sql("UPDATE transferencias_sucursal SET estado = 'CANCELADA', cancelado_por = :u, cancelado_en = now() WHERE id = :id")
                .param("u", ctx.usuarioId()).param("id", id).update();
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "TRANSFERENCIA_CANCELADA",
                "transferencia", id, Map.of("numero", c.numero()));
        return obtener(ctx, id);
    }

    // ---------------------------------------------------------------------
    // Consultas
    // ---------------------------------------------------------------------
    public List<TransferenciaResumen> listar(ContextoSucursal ctx, String direccion, String estado) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.id, t.numero, t.estado, t.sucursal_origen_id, so.nombre AS origen, t.sucursal_destino_id,
                       sd.nombre AS destino,
                       (SELECT COUNT(*) FROM detalle_transferencia d WHERE d.transferencia_id = t.id) AS productos,
                       (SELECT COALESCE(SUM(COALESCE(d.cantidad_enviada, d.cantidad_solicitada)), 0)
                          FROM detalle_transferencia d WHERE d.transferencia_id = t.id) AS unidades,
                       u.nombre_completo AS solicitado_por, t.solicitado_en,
                       GREATEST(t.solicitado_en, t.enviado_en, t.recibido_en, t.cancelado_en) AS actualizado_en
                FROM transferencias_sucursal t
                JOIN sucursales so ON so.id = t.sucursal_origen_id
                JOIN sucursales sd ON sd.id = t.sucursal_destino_id
                JOIN usuarios u ON u.id = t.solicitado_por
                WHERE\s""");
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("s", ctx.sucursalId());
        switch (direccion == null ? "" : direccion) {
            case "ENTRANTES" -> sql.append("t.sucursal_destino_id = :s");
            case "SALIENTES" -> sql.append("t.sucursal_origen_id = :s");
            default -> sql.append("(t.sucursal_origen_id = :s OR t.sucursal_destino_id = :s)");
        }
        if (estado != null && !estado.isBlank()) {
            sql.append(" AND t.estado = :estado");
            p.put("estado", estado);
        }
        sql.append(" ORDER BY actualizado_en DESC LIMIT 200");
        return jdbc.sql(sql.toString()).params(p).query(TransferenciaResumen.class).list();
    }

    public Transferencia obtener(ContextoSucursal ctx, long id) {
        record Cab(long id, String numero, String estado, long sucursalOrigenId, String origen, long sucursalDestinoId,
                   String destino, String observaciones, String solicitadoPor, OffsetDateTime solicitadoEn,
                   String enviadoPor, OffsetDateTime enviadoEn, String recibidoPor, OffsetDateTime recibidoEn,
                   String canceladoPor, OffsetDateTime canceladoEn) {
        }
        Cab c = jdbc.sql("""
                SELECT t.id, t.numero, t.estado, t.sucursal_origen_id, so.nombre AS origen, t.sucursal_destino_id,
                       sd.nombre AS destino, t.observaciones,
                       us.nombre_completo AS solicitado_por, t.solicitado_en,
                       ue.nombre_completo AS enviado_por, t.enviado_en,
                       ur.nombre_completo AS recibido_por, t.recibido_en,
                       uc.nombre_completo AS cancelado_por, t.cancelado_en
                FROM transferencias_sucursal t
                JOIN sucursales so ON so.id = t.sucursal_origen_id
                JOIN sucursales sd ON sd.id = t.sucursal_destino_id
                JOIN usuarios us ON us.id = t.solicitado_por
                LEFT JOIN usuarios ue ON ue.id = t.enviado_por
                LEFT JOIN usuarios ur ON ur.id = t.recibido_por
                LEFT JOIN usuarios uc ON uc.id = t.cancelado_por
                WHERE t.id = :id AND (t.sucursal_origen_id = :s OR t.sucursal_destino_id = :s)""")
                .param("id", id).param("s", ctx.sucursalId())
                .query(Cab.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Transferencia no encontrada para esta sucursal."));

        record Det(long id, long productoId, String sku, String nombreComercial, String presentacion,
                   int cantidadSolicitada, Integer cantidadEnviada, int stockOrigen) {
        }
        List<Det> dets = jdbc.sql("""
                SELECT d.id, d.producto_id, p.sku, p.nombre_comercial, p.presentacion, d.cantidad_solicitada,
                       d.cantidad_enviada, COALESCE(i.existencia, 0) AS stock_origen
                FROM detalle_transferencia d
                JOIN productos p ON p.id = d.producto_id
                LEFT JOIN inventario_sucursal i ON i.producto_id = d.producto_id AND i.sucursal_id = :o
                WHERE d.transferencia_id = :t ORDER BY p.nombre_comercial""")
                .param("t", id).param("o", c.sucursalOrigenId()).query(Det.class).list();

        Map<Long, List<LoteTransferido>> lotes = new HashMap<>();
        jdbc.sql("""
                SELECT l.detalle_id, l.numero_lote, l.fecha_vencimiento, l.cantidad
                FROM detalle_transferencia_lote l JOIN detalle_transferencia d ON d.id = l.detalle_id
                WHERE d.transferencia_id = :t ORDER BY l.id""")
                .param("t", id)
                .query((rs, n) -> lotes.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                        .add(new LoteTransferido(rs.getString(2), rs.getDate(3).toLocalDate(), rs.getInt(4))))
                .list();

        List<LineaTransferencia> lineas = dets.stream().map(d -> new LineaTransferencia(d.productoId(), d.sku(),
                d.nombreComercial(), d.presentacion(), d.cantidadSolicitada(), d.cantidadEnviada(), d.stockOrigen(),
                lotes.getOrDefault(d.id(), List.of()))).toList();

        return new Transferencia(c.id(), c.numero(), c.estado(), c.sucursalOrigenId(), c.origen(), c.sucursalDestinoId(),
                c.destino(), c.observaciones(), c.solicitadoPor(), c.solicitadoEn(), c.enviadoPor(), c.enviadoEn(),
                c.recibidoPor(), c.recibidoEn(), c.canceladoPor(), c.canceladoEn(), lineas);
    }

    private Cabecera bloquear(long id) {
        return jdbc.sql("""
                SELECT id, numero, estado, sucursal_origen_id, sucursal_destino_id
                FROM transferencias_sucursal WHERE id = :id FOR UPDATE""")
                .param("id", id).query(Cabecera.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Transferencia no encontrada."));
    }

    private static void exigirEstado(Cabecera c, String esperado) {
        if (!esperado.equals(c.estado())) {
            throw NegocioException.conflicto("ESTADO_INVALIDO",
                    "La transferencia " + c.numero() + " está " + c.estado() + "; se esperaba " + esperado + ".");
        }
    }

    private static void exigirSupervisor(ContextoSucursal ctx) {
        if (!ctx.rol().esSupervisor()) {
            throw NegocioException.prohibido("Solo un encargado o administrador gestiona transferencias.");
        }
    }

    private String siguienteNumero(long sucursalId) {
        jdbc.sql("INSERT INTO correlativos (sucursal_id, tipo_documento) VALUES (:s, 'TRANSFERENCIA') ON CONFLICT DO NOTHING")
                .param("s", sucursalId).update();
        long n = jdbc.sql("""
                UPDATE correlativos SET siguiente = siguiente + 1
                WHERE sucursal_id = :s AND tipo_documento = 'TRANSFERENCIA' RETURNING siguiente - 1""")
                .param("s", sucursalId).query(Long.class).single();
        String codigo = jdbc.sql("SELECT codigo FROM sucursales WHERE id = :s").param("s", sucursalId)
                .query(String.class).single();
        return "TR-%s-%06d".formatted(codigo, n);
    }
}
