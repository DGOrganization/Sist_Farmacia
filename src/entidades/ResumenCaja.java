package entidades;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Totales de uno o varios turnos (corte del turno o corte del día). */
public class ResumenCaja {

    private BigDecimal _fondo = BigDecimal.ZERO;
    private BigDecimal _ventas = BigDecimal.ZERO;
    private int _numeroVentas;
    private BigDecimal _devoluciones = BigDecimal.ZERO;
    private BigDecimal _entradas = BigDecimal.ZERO;
    private BigDecimal _salidas = BigDecimal.ZERO;
    private BigDecimal _esperado = BigDecimal.ZERO;
    private BigDecimal _ganancia = BigDecimal.ZERO;
    private List<MovimientoCaja> _movimientos = new ArrayList<>();

    public BigDecimal getFondo() {
        return _fondo;
    }

    public void setFondo(BigDecimal v) {
        this._fondo = v;
    }

    public BigDecimal getVentas() {
        return _ventas;
    }

    public void setVentas(BigDecimal v) {
        this._ventas = v;
    }

    public int getNumeroVentas() {
        return _numeroVentas;
    }

    public void setNumeroVentas(int n) {
        this._numeroVentas = n;
    }

    public BigDecimal getDevoluciones() {
        return _devoluciones;
    }

    public void setDevoluciones(BigDecimal v) {
        this._devoluciones = v;
    }

    /** Ventas menos devoluciones. */
    public BigDecimal getVentasNetas() {
        return _ventas.subtract(_devoluciones);
    }

    public BigDecimal getEntradas() {
        return _entradas;
    }

    public void setEntradas(BigDecimal v) {
        this._entradas = v;
    }

    public BigDecimal getSalidas() {
        return _salidas;
    }

    public void setSalidas(BigDecimal v) {
        this._salidas = v;
    }

    /** Efectivo que debería haber en caja: fondo + ventas - devoluciones + entradas - salidas. */
    public BigDecimal getEsperado() {
        return _esperado;
    }

    public void setEsperado(BigDecimal v) {
        this._esperado = v;
    }

    public BigDecimal getGanancia() {
        return _ganancia;
    }

    public void setGanancia(BigDecimal v) {
        this._ganancia = v;
    }

    public List<MovimientoCaja> getMovimientos() {
        return _movimientos;
    }

    public void setMovimientos(List<MovimientoCaja> movimientos) {
        this._movimientos = movimientos;
    }
}
