package controlador;

import configuracion.Terminal;
import entidades.MovimientoCaja;
import entidades.ResumenCaja;
import entidades.TurnoCaja;
import java.awt.Component;
import java.math.BigDecimal;
import java.time.LocalDate;
import modelo.Caja_modelo;

/** Operaciones de la caja configurada en este equipo (Terminal.properties). */
public class Caja_controlador {

    private final Caja_modelo modelo;

    public Caja_controlador(Component padre) {
        this.modelo = new Caja_modelo(padre);
    }

    public TurnoCaja TurnoAbierto() {
        return modelo.TurnoAbierto(Terminal.getCaja());
    }

    public int Abrir(int empleado, BigDecimal fondo) {
        return modelo.Abrir(Terminal.getCaja(), empleado, fondo);
    }

    public boolean RegistrarMovimiento(int empleado, MovimientoCaja mov) {
        return modelo.RegistrarMovimiento(Terminal.getCaja(), empleado, mov);
    }

    public ResumenCaja Resumen(TurnoCaja turno) {
        return modelo.Resumen(turno.getId());
    }

    public int[] TurnosDia(LocalDate dia) {
        return modelo.TurnosDia(Terminal.getCaja(), dia);
    }

    public ResumenCaja ResumenDia(LocalDate dia) {
        return modelo.Resumen(TurnosDia(dia));
    }

    public BigDecimal[] Cerrar(TurnoCaja turno, int empleado, BigDecimal contado, String observacion) {
        return modelo.Cerrar(turno.getId(), empleado, contado, observacion);
    }
}
