package com.farmacia.pos.caja;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.caja.CajaDtos.CerrarTurnoRequest;
import com.farmacia.pos.caja.CajaDtos.Movimiento;
import com.farmacia.pos.caja.CajaDtos.MovimientoRequest;
import com.farmacia.pos.caja.CajaDtos.ResumenTurno;
import com.farmacia.pos.caja.CajaDtos.Turno;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.seguridad.ContextoSucursal;

/**
 * Movimientos de efectivo, corte X (parcial) y cierre/corte Z con arqueo.
 * Efectivo esperado = fondo + efectivo aplicado a ventas completadas + ingresos − egresos.
 */
@Service
public class CierreCajaService {

    private final JdbcClient jdbc;
    private final CajaService cajas;
    private final AuditoriaService auditoria;

    public CierreCajaService(JdbcClient jdbc, CajaService cajas, AuditoriaService auditoria) {
        this.jdbc = jdbc;
        this.cajas = cajas;
        this.auditoria = auditoria;
    }

    public ResumenTurno resumen(ContextoSucursal ctx, long turnoId) {
        Turno t = cajas.turno(ctx, turnoId);
        record Ventas(int ventas, int anuladas, BigDecimal totalVendido, BigDecimal totalAnulado) {
        }
        Ventas v = jdbc.sql("""
                SELECT COUNT(*) FILTER (WHERE estado = 'COMPLETADA') AS ventas,
                       COUNT(*) FILTER (WHERE estado = 'ANULADA') AS anuladas,
                       COALESCE(SUM(total) FILTER (WHERE estado = 'COMPLETADA'), 0) AS total_vendido,
                       COALESCE(SUM(total) FILTER (WHERE estado = 'ANULADA'), 0) AS total_anulado
                FROM ventas WHERE turno_id = :t""")
                .param("t", turnoId).query(Ventas.class).single();
        Map<String, BigDecimal> porMetodo = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT p.metodo, SUM(p.monto) FROM pagos_venta p JOIN ventas v ON v.id = p.venta_id
                WHERE v.turno_id = :t AND v.estado = 'COMPLETADA' GROUP BY p.metodo""")
                .param("t", turnoId)
                .query((rs, n) -> porMetodo.put(rs.getString(1), rs.getBigDecimal(2))).list();
        List<Movimiento> movimientos = jdbc.sql("""
                SELECT m.id, m.tipo, m.monto, m.motivo, u.nombre_completo AS usuario, m.creado_en
                FROM movimientos_caja m JOIN usuarios u ON u.id = m.usuario_id
                WHERE m.turno_id = :t ORDER BY m.creado_en""")
                .param("t", turnoId).query(Movimiento.class).list();
        BigDecimal ingresos = sumar(movimientos, "INGRESO");
        BigDecimal egresos = sumar(movimientos, "EGRESO");
        BigDecimal efectivo = porMetodo.getOrDefault("EFECTIVO", BigDecimal.ZERO);
        BigDecimal esperado = t.montoApertura().add(efectivo).add(ingresos).subtract(egresos);
        return new ResumenTurno(t, v.ventas(), v.anuladas(), v.totalVendido(), v.totalAnulado(), efectivo,
                porMetodo.getOrDefault("TARJETA", BigDecimal.ZERO),
                porMetodo.getOrDefault("TRANSFERENCIA", BigDecimal.ZERO), ingresos, egresos, esperado, movimientos);
    }

    @Transactional
    public ResumenTurno registrarMovimiento(ContextoSucursal ctx, long turnoId, MovimientoRequest req) {
        bloquearTurnoAbierto(ctx, turnoId);
        if ("EGRESO".equals(req.tipo())) {
            BigDecimal disponible = resumen(ctx, turnoId).efectivoEsperado();
            if (req.monto().compareTo(disponible) > 0) {
                throw NegocioException.invalido("EFECTIVO_INSUFICIENTE",
                        "El egreso supera el efectivo disponible en caja (" + disponible + ").");
            }
        }
        long id = jdbc.sql("""
                INSERT INTO movimientos_caja (turno_id, tipo, monto, motivo, usuario_id)
                VALUES (:t, :tipo, :monto, :motivo, :uid) RETURNING id""")
                .param("t", turnoId).param("tipo", req.tipo()).param("monto", req.monto())
                .param("motivo", req.motivo().trim()).param("uid", ctx.usuarioId())
                .query(Long.class).single();
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "MOVIMIENTO_CAJA",
                "movimiento_caja", id, Map.of("tipo", req.tipo(), "monto", req.monto(), "turnoId", turnoId));
        return resumen(ctx, turnoId);
    }

    /**
     * Cierre (corte Z). El FOR UPDATE espera a que terminen las ventas en curso (que toman FOR SHARE)
     * y a partir de aquí ninguna venta nueva puede usar el turno.
     */
    @Transactional
    public ResumenTurno cerrar(ContextoSucursal ctx, long turnoId, CerrarTurnoRequest req) {
        bloquearTurnoAbierto(ctx, turnoId);
        ResumenTurno r = resumen(ctx, turnoId);
        BigDecimal diferencia = req.efectivoDeclarado().subtract(r.efectivoEsperado());
        String obs = req.observaciones() == null ? "" : req.observaciones().trim();
        if (diferencia.signum() != 0 && obs.length() < 5) {
            throw NegocioException.invalido("OBSERVACION_REQUERIDA",
                    "Hay una diferencia de " + diferencia + ": explique el faltante/sobrante en observaciones.");
        }
        jdbc.sql("""
                UPDATE cajas_turnos SET estado = 'CERRADO', cerrado_en = now(), cerrado_por = :uid,
                    efectivo_esperado = :esp, efectivo_declarado = :decl, diferencia = :dif, observaciones = :obs
                WHERE id = :id""")
                .param("uid", ctx.usuarioId()).param("esp", r.efectivoEsperado())
                .param("decl", req.efectivoDeclarado()).param("dif", diferencia)
                .param("obs", obs.isEmpty() ? null : obs).param("id", turnoId).update();
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "TURNO_CERRADO", "turno",
                turnoId, Map.of("esperado", r.efectivoEsperado(), "declarado", req.efectivoDeclarado(),
                        "diferencia", diferencia));
        return resumen(ctx, turnoId);
    }

    /** Turnos de la sucursal activa en un rango de fechas (el cajero solo ve los suyos). */
    public List<Turno> historial(ContextoSucursal ctx, LocalDate desde, LocalDate hasta, String zona) {
        StringBuilder sql = new StringBuilder(CajaService.SELECT_TURNO + """
                 WHERE t.sucursal_id = :sid
                   AND (t.abierto_en AT TIME ZONE :zona)::date BETWEEN :desde AND :hasta""");
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("sid", ctx.sucursalId());
        p.put("zona", zona);
        p.put("desde", desde);
        p.put("hasta", hasta);
        if (!ctx.rol().esSupervisor()) {
            sql.append(" AND t.usuario_id = :uid");
            p.put("uid", ctx.usuarioId());
        }
        sql.append(" ORDER BY t.abierto_en DESC LIMIT 300");
        return jdbc.sql(sql.toString()).params(p).query(Turno.class).list();
    }

    private void bloquearTurnoAbierto(ContextoSucursal ctx, long turnoId) {
        record Fila(long usuarioId, String estado) {
        }
        Fila f = jdbc.sql("SELECT usuario_id, estado FROM cajas_turnos WHERE id = :id AND sucursal_id = :sid FOR UPDATE")
                .param("id", turnoId).param("sid", ctx.sucursalId())
                .query(Fila.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Turno no encontrado en esta sucursal."));
        if (!ctx.rol().esSupervisor() && f.usuarioId() != ctx.usuarioId()) {
            throw NegocioException.prohibido("Solo el titular del turno o un supervisor puede operar esta caja.");
        }
        if (!"ABIERTO".equals(f.estado())) {
            throw NegocioException.conflicto("TURNO_CERRADO", "El turno ya está cerrado.");
        }
    }

    private static BigDecimal sumar(List<Movimiento> movs, String tipo) {
        return movs.stream().filter(m -> tipo.equals(m.tipo())).map(Movimiento::monto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
