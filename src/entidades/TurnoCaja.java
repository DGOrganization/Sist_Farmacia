package entidades;

import java.math.BigDecimal;
import java.sql.Timestamp;

/** Turno de caja: desde la apertura con un fondo inicial hasta el cierre (tabla cortecajas). */
public class TurnoCaja {

    private int _id;
    private int _caja;
    private String _nombreCaja;
    private int _empleado;
    private String _nombreEmpleado;
    private Timestamp _apertura;
    private BigDecimal _fondo = BigDecimal.ZERO;

    public int getId() {
        return _id;
    }

    public void setId(int id) {
        this._id = id;
    }

    public int getCaja() {
        return _caja;
    }

    public void setCaja(int caja) {
        this._caja = caja;
    }

    public String getNombreCaja() {
        return _nombreCaja;
    }

    public void setNombreCaja(String nombre) {
        this._nombreCaja = nombre;
    }

    public int getEmpleado() {
        return _empleado;
    }

    public void setEmpleado(int empleado) {
        this._empleado = empleado;
    }

    public String getNombreEmpleado() {
        return _nombreEmpleado;
    }

    public void setNombreEmpleado(String nombre) {
        this._nombreEmpleado = nombre;
    }

    public Timestamp getApertura() {
        return _apertura;
    }

    public void setApertura(Timestamp apertura) {
        this._apertura = apertura;
    }

    public BigDecimal getFondo() {
        return _fondo;
    }

    public void setFondo(BigDecimal fondo) {
        this._fondo = fondo;
    }
}
