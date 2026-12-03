/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package entidades;

/**
 *
 * @author dakrpastiursSennin
 */
public class Municipio {
    private int _id;
    private String _nombre;
    private boolean _estado;
    /** Código del Ministerio de Hacienda (CAT-013). */
    private String _codigo;
    private Departamento _departamento;
    private java.util.List<Distrito> _distritos = new java.util.ArrayList<>();

    public String getCodigo() {
        return _codigo;
    }

    public void setCodigo(String _codigo) {
        this._codigo = _codigo;
    }

    public Departamento getDepartamento() {
        return _departamento;
    }

    public void setDepartamento(Departamento _departamento) {
        this._departamento = _departamento;
    }

    /** Distritos del municipio (división territorial vigente desde mayo de 2024). */
    public java.util.List<Distrito> getDistritos() {
        return _distritos;
    }

    public void setDistritos(java.util.List<Distrito> _distritos) {
        this._distritos = _distritos;
    }

    public int getId() {
        return _id;
    }

    public void setId(int _id) {
        this._id = _id;
    }

    public String getNombre() {
        return _nombre;
    }

    public void setNombre(String _nombre) {
        this._nombre = _nombre;
    }

    public boolean isEstado() {
        return _estado;
    }

    public void setEstado(boolean _estado) {
        this._estado = _estado;
    }

    public Municipio() {
    }

    public Municipio(int _id, String _nombre, boolean _estado) {
        this._id = _id;
        this._nombre = _nombre;
        this._estado = _estado;
    }

    public Municipio(int _id) {
        this._id = _id;
    }
    
    @Override
    public String toString() {
        return _nombre;
    }
    
}
