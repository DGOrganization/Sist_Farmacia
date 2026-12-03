package entidades;

import java.math.BigDecimal;
import java.sql.Timestamp;

/** Entrada ('E') o salida ('S') de efectivo durante un turno. */
public class MovimientoCaja {

    private int _id;
    private char _tipo;
    private BigDecimal _monto;
    private String _concepto;
    private Timestamp _fecha;

    public MovimientoCaja() {
    }

    public MovimientoCaja(char tipo, BigDecimal monto, String concepto) {
        this._tipo = tipo;
        this._monto = monto;
        this._concepto = concepto;
    }

    public int getId() {
        return _id;
    }

    public void setId(int id) {
        this._id = id;
    }

    public char getTipo() {
        return _tipo;
    }

    public void setTipo(char tipo) {
        this._tipo = tipo;
    }

    public boolean isEntrada() {
        return _tipo == 'E';
    }

    public BigDecimal getMonto() {
        return _monto;
    }

    public void setMonto(BigDecimal monto) {
        this._monto = monto;
    }

    public String getConcepto() {
        return _concepto;
    }

    public void setConcepto(String concepto) {
        this._concepto = concepto;
    }

    public Timestamp getFecha() {
        return _fecha;
    }

    public void setFecha(Timestamp fecha) {
        this._fecha = fecha;
    }
}
