package com.farmacia.pos.inventario;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.catalogo.CatalogoDtos.IngresoLoteRequest;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.seguridad.ContextoSucursal;

/**
 * Operaciones que modifican existencias. Regla: inventario_sucursal.existencia es siempre
 * la suma de lotes.cantidad del producto en la sucursal; ambos se actualizan en la misma transacción.
 */
@Service
public class InventarioService {

    private final JdbcClient jdbc;
    private final AuditoriaService auditoria;

    public InventarioService(JdbcClient jdbc, AuditoriaService auditoria) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
    }

    /** Recepción de mercadería: suma un lote (o incrementa uno existente) en la sucursal activa. */
    @Transactional
    public long ingresarLote(ContextoSucursal ctx, IngresoLoteRequest r) {
        if (!r.fechaVencimiento().isAfter(LocalDate.now())) {
            throw NegocioException.invalido("LOTE_VENCIDO", "No se puede ingresar un lote vencido o que vence hoy.");
        }
        boolean existe = jdbc.sql("SELECT EXISTS (SELECT 1 FROM productos WHERE id = :id AND activo)")
                .param("id", r.productoId()).query(Boolean.class).single();
        if (!existe) {
            throw NegocioException.noEncontrado("Producto no encontrado o inactivo.");
        }

        // Bloquea (o crea) la fila de inventario para serializar cambios concurrentes de stock.
        jdbc.sql("""
                INSERT INTO inventario_sucursal (sucursal_id, producto_id) VALUES (:sid, :pid)
                ON CONFLICT (sucursal_id, producto_id) DO NOTHING""")
                .param("sid", ctx.sucursalId()).param("pid", r.productoId()).update();
        jdbc.sql("SELECT id FROM inventario_sucursal WHERE sucursal_id = :sid AND producto_id = :pid FOR UPDATE")
                .param("sid", ctx.sucursalId()).param("pid", r.productoId()).query(Long.class).single();

        String numero = r.numeroLote().trim().toUpperCase();
        LocalDate vencExistente = jdbc.sql("""
                SELECT fecha_vencimiento FROM lotes
                WHERE sucursal_id = :sid AND producto_id = :pid AND numero_lote = :num""")
                .param("sid", ctx.sucursalId()).param("pid", r.productoId()).param("num", numero)
                .query(LocalDate.class).optional().orElse(null);
        if (vencExistente != null && !vencExistente.equals(r.fechaVencimiento())) {
            throw NegocioException.conflicto("LOTE_INCONSISTENTE",
                    "El lote " + numero + " ya existe con vencimiento " + vencExistente + ".");
        }

        long loteId = jdbc.sql("""
                INSERT INTO lotes (sucursal_id, producto_id, numero_lote, fecha_vencimiento, cantidad, costo_unitario)
                VALUES (:sid, :pid, :num, :venc, :cant, :costo)
                ON CONFLICT (sucursal_id, producto_id, numero_lote)
                DO UPDATE SET cantidad = lotes.cantidad + EXCLUDED.cantidad, costo_unitario = EXCLUDED.costo_unitario
                RETURNING id""")
                .param("sid", ctx.sucursalId()).param("pid", r.productoId()).param("num", numero)
                .param("venc", r.fechaVencimiento()).param("cant", r.cantidad()).param("costo", r.costoUnitario())
                .query(Long.class).single();

        jdbc.sql("""
                UPDATE inventario_sucursal SET existencia = existencia + :cant, actualizado_en = now()
                WHERE sucursal_id = :sid AND producto_id = :pid""")
                .param("cant", r.cantidad()).param("sid", ctx.sucursalId()).param("pid", r.productoId()).update();

        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "LOTE_INGRESADO",
                "lote", loteId, Map.of("productoId", r.productoId(), "lote", numero, "cantidad", r.cantidad()));
        return loteId;
    }
}
