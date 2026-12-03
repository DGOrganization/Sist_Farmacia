package com.farmacia.pos.caja;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.farmacia.pos.auditoria.AuditoriaService;
import com.farmacia.pos.caja.CajaDtos.AbrirTurnoRequest;
import com.farmacia.pos.caja.CajaDtos.CajaEstado;
import com.farmacia.pos.caja.CajaDtos.Turno;
import com.farmacia.pos.common.NegocioException;
import com.farmacia.pos.seguridad.ContextoSucursal;

@Service
public class CajaService {

    static final String SELECT_TURNO = """
            SELECT t.id, t.caja_id, c.nombre AS caja, t.sucursal_id, t.usuario_id, u.nombre_completo AS cajero,
                   t.estado, t.monto_apertura, t.abierto_en, t.cerrado_en, t.efectivo_esperado,
                   t.efectivo_declarado, t.diferencia, t.observaciones
            FROM cajas_turnos t
            JOIN cajas c ON c.id = t.caja_id
            JOIN usuarios u ON u.id = t.usuario_id
            """;

    private final JdbcClient jdbc;
    private final AuditoriaService auditoria;

    public CajaService(JdbcClient jdbc, AuditoriaService auditoria) {
        this.jdbc = jdbc;
        this.auditoria = auditoria;
    }

    public List<CajaEstado> cajas(ContextoSucursal ctx) {
        return jdbc.sql("""
                SELECT c.id, c.nombre, t.id AS turno_id, u.nombre_completo AS cajero
                FROM cajas c
                LEFT JOIN cajas_turnos t ON t.caja_id = c.id AND t.estado = 'ABIERTO'
                LEFT JOIN usuarios u ON u.id = t.usuario_id
                WHERE c.sucursal_id = :sid AND c.activa ORDER BY c.nombre""")
                .param("sid", ctx.sucursalId()).query(CajaEstado.class).list();
    }

    /** Turno abierto del usuario en la sucursal activa. */
    public Optional<Turno> turnoActual(ContextoSucursal ctx) {
        return jdbc.sql(SELECT_TURNO + " WHERE t.usuario_id = :uid AND t.sucursal_id = :sid AND t.estado = 'ABIERTO'")
                .param("uid", ctx.usuarioId()).param("sid", ctx.sucursalId())
                .query(Turno.class).optional();
    }

    public Turno turno(ContextoSucursal ctx, long turnoId) {
        Turno t = jdbc.sql(SELECT_TURNO + " WHERE t.id = :id AND t.sucursal_id = :sid")
                .param("id", turnoId).param("sid", ctx.sucursalId())
                .query(Turno.class).optional()
                .orElseThrow(() -> NegocioException.noEncontrado("Turno no encontrado en esta sucursal."));
        if (!ctx.rol().esSupervisor() && t.usuarioId() != ctx.usuarioId()) {
            throw NegocioException.prohibido("Solo puede consultar sus propios turnos.");
        }
        return t;
    }

    @Transactional
    public Turno abrir(ContextoSucursal ctx, AbrirTurnoRequest req) {
        boolean cajaValida = jdbc.sql("SELECT EXISTS (SELECT 1 FROM cajas WHERE id = :id AND sucursal_id = :sid AND activa)")
                .param("id", req.cajaId()).param("sid", ctx.sucursalId()).query(Boolean.class).single();
        if (!cajaValida) {
            throw NegocioException.invalido("CAJA_INVALIDA", "La caja no pertenece a la sucursal activa.");
        }
        long id;
        try {
            id = jdbc.sql("""
                    INSERT INTO cajas_turnos (caja_id, sucursal_id, usuario_id, monto_apertura)
                    VALUES (:caja, :sid, :uid, :monto) RETURNING id""")
                    .param("caja", req.cajaId()).param("sid", ctx.sucursalId()).param("uid", ctx.usuarioId())
                    .param("monto", req.montoApertura())
                    .query(Long.class).single();
        } catch (DuplicateKeyException e) {
            throw NegocioException.conflicto("TURNO_YA_ABIERTO",
                    "La caja ya está en uso o usted ya tiene un turno abierto.");
        }
        auditoria.registrar(ctx.usuarioId(), ctx.usuario().username(), ctx.sucursalId(), "TURNO_ABIERTO",
                "turno", id, Map.of("cajaId", req.cajaId(), "montoApertura", req.montoApertura()));
        return turno(ctx, id);
    }
}
