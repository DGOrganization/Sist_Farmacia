/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package entidades;

import java.sql.Date;
import java.util.List;

/**
 *
 * @author dakrpastiursSennin
 */
public class Cliente extends Persona{
    private int _id;
    
    public int getId() {
        return _id;
    }

    public void setId(int _id) {
        this._id = _id;
    }

    public Cliente() {
    }

    public Cliente(int _id) {
        this._id = _id;
    }

    public Cliente(int _id, String _nombre, String _apellidopaterno, String _apellidomaterno, String _dui, String _nit, String _sexo, Date _nacimiento, String _direccion, Municipio _municipio, List<Telefono> _telefono, String _email, boolean _estado) {
        super(_id, _nombre, _apellidopaterno, _apellidomaterno, _dui, _nit, _sexo, _nacimiento, _direccion, _municipio, _telefono, _email, _estado);
    }

    // Datos para el Comprobante de Crédito Fiscal (el NIT está en Persona).
    private String _nrc;
    private String _giro;

    public String getNrc() {
        return _nrc;
    }

    public void setNrc(String nrc) {
        this._nrc = nrc;
    }

    public String getGiro() {
        return _giro;
    }

    public void setGiro(String giro) {
        this._giro = giro;
    }

    /** Venta sin cliente registrado. */
    public boolean esConsumidorFinal() {
        return _id == 0;
    }

    /** Verdadero si tiene NRC, NIT y giro, necesarios para emitirle Crédito Fiscal. */
    public boolean tieneDatosFiscales() {
        return !vacio(_nrc) && !vacio(getNit()) && !vacio(_giro);
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    /** Nombre completo sin apellidos vacíos. */
    public String getNombreCompleto() {
        StringBuilder sb = new StringBuilder();
        for (String parte : new String[]{getNombre(), getApellidoPaterno(), getApellidoMaterno()}) {
            if (!vacio(parte)) {
                sb.append(sb.length() > 0 ? " " : "").append(parte.trim());
            }
        }
        return sb.toString();
    }

    @Override
    public String toString() {
        return esConsumidorFinal() && vacio(getNombre()) ? "Consumidor final" : getNombreCompleto();
    }
    
    
    
}
