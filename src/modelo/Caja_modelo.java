package modelo;

import entidades.MovimientoCaja;
import entidades.ResumenCaja;
import entidades.TurnoCaja;
import java.awt.Component;
import java.math.BigDecimal;
import java.sql.Array;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Turnos de caja: apertura, entradas/salidas, resumen y cierre (funciones de bd_SistFarmaciaMejoras.sql). */
public class Caja_modelo {

    private final Component padre;

    public Caja_modelo(Component padre) {
        this.padre = padre;
    }

    /** Turno abierto de la caja, o null si está cerrada. */
    public TurnoCaja TurnoAbierto(int caja) {
        try (Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenerturnoabierto(?) }")) {
            cmd.setInt(1, caja);
            try (ResultSet r = cmd.executeQuery()) {
                if (r.next()) {
                    TurnoCaja t = new TurnoCaja();
                    t.setId(r.getInt("cod"));
                    t.setCaja(r.getInt("codcaja"));
                    t.setNombreCaja(r.getString("nomcaja"));
                    t.setEmpleado(r.getInt("codempleado"));
                    t.setNombreEmpleado(r.getString("empleado"));
                    t.setApertura(r.getTimestamp("apertura"));
                    t.setFondo(r.getBigDecimal("fondo"));
                    return t;
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
        }
        return null;
    }

    /** Abre la caja con el fondo indicado; devuelve el turno o 0 si no se pudo. */
    public int Abrir(int caja, int empleado, BigDecimal fondo) {
        try (Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call abrircaja(?, ?, ?) }")) {
            cmd.setInt(1, caja);
            cmd.setInt(2, empleado);
            cmd.setBigDecimal(3, fondo);
            try (ResultSet r = cmd.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
        }
        return 0;
    }

    public boolean RegistrarMovimiento(int caja, int empleado, MovimientoCaja mov) {
        try (Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call registrarmovimientocaja(?, ?, ?, ?, ?) }")) {
            cmd.setInt(1, caja);
            cmd.setInt(2, empleado);
            cmd.setString(3, String.valueOf(mov.getTipo()));
            cmd.setBigDecimal(4, mov.getMonto());
            cmd.setString(5, mov.getConcepto());
            try (ResultSet r = cmd.executeQuery()) {
                return r.next();
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
        }
        return false;
    }

    /** Turnos de la caja abiertos en el día indicado. */
    public int[] TurnosDia(int caja, LocalDate dia) {
        try (Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call turnosdia(?, ?) }")) {
            cmd.setInt(1, caja);
            cmd.setDate(2, java.sql.Date.valueOf(dia));
            try (ResultSet r = cmd.executeQuery()) {
                if (r.next()) {
                    Integer[] ids = (Integer[]) r.getArray(1).getArray();
                    int[] res = new int[ids.length];
                    for (int i = 0; i < ids.length; i++) {
                        res[i] = ids[i];
                    }
                    return res;
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
        }
        return new int[0];
    }

    /** Totales y movimientos de efectivo de los turnos indicados. */
    public ResumenCaja Resumen(int... turnos) {
        ResumenCaja res = new ResumenCaja();
        try (Connection conn = new Conexion().getConnection()) {
            Integer[] ids = new Integer[turnos.length];
            for (int i = 0; i < turnos.length; i++) {
                ids[i] = turnos[i];
            }
            Array arreglo = conn.createArrayOf("int4", ids);
            try (CallableStatement cmd = conn.prepareCall("{ call resumencaja(?) }")) {
                cmd.setArray(1, arreglo);
                try (ResultSet r = cmd.executeQuery()) {
                    if (r.next()) {
                        res.setFondo(r.getBigDecimal("fondo"));
                        res.setVentas(r.getBigDecimal("ventas"));
                        res.setNumeroVentas(r.getInt("nventas"));
                        res.setDevoluciones(r.getBigDecimal("devoluciones"));
                        res.setEntradas(r.getBigDecimal("entradas"));
                        res.setSalidas(r.getBigDecimal("salidas"));
                        res.setEsperado(r.getBigDecimal("esperado"));
                        res.setGanancia(r.getBigDecimal("ganancia"));
                    }
                }
            }
            List<MovimientoCaja> movs = new ArrayList<>();
            try (CallableStatement cmd = conn.prepareCall("{ call obtenermovimientoscaja(?) }")) {
                cmd.setArray(1, arreglo);
                try (ResultSet r = cmd.executeQuery()) {
                    while (r.next()) {
                        MovimientoCaja m = new MovimientoCaja(r.getString("tipo").charAt(0), r.getBigDecimal("monto"),
                                r.getString("concepto"));
                        m.setId(r.getInt("cod"));
                        m.setFecha(r.getTimestamp("fecha"));
                        movs.add(m);
                    }
                }
            }
            res.setMovimientos(movs);
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
        }
        return res;
    }

    /** Cierra el turno; devuelve {efectivo esperado, diferencia} o null si no se pudo. */
    public BigDecimal[] Cerrar(int turno, int empleado, BigDecimal contado, String observacion) {
        try (Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call cerrarcaja(?, ?, ?, ?) }")) {
            cmd.setInt(1, turno);
            cmd.setInt(2, empleado);
            cmd.setBigDecimal(3, contado);
            if (observacion == null || observacion.isBlank()) {
                cmd.setNull(4, java.sql.Types.VARCHAR);
            } else {
                cmd.setString(4, observacion.trim());
            }
            try (ResultSet r = cmd.executeQuery()) {
                if (r.next()) {
                    return new BigDecimal[]{r.getBigDecimal("calculado"), r.getBigDecimal("diferencia")};
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
        }
        return null;
    }
}
