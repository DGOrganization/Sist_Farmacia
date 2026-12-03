/*
 * Sistema Farmacia - división territorial vigente (Ley Especial para la
 * Reestructuración Municipal, en vigor desde el 1 de mayo de 2024).
 */
package entidades;

/**
 * Distrito: unidad territorial vigente desde mayo de 2024 (los 262 antiguos
 * municipios). Pertenece a uno de los 44 municipios nuevos.
 */
public class Distrito {
    private int _id;
    private String _codigo;
    private String _nombre;
    private boolean _estado = true;
    private Municipio _municipio;

    public Distrito() {
    }

    public Distrito(int _id) {
        this._id = _id;
    }

    public Distrito(int _id, String _codigo, String _nombre, Municipio _municipio) {
        this._id = _id;
        this._codigo = _codigo;
        this._nombre = _nombre;
        this._municipio = _municipio;
    }

    public int getId() {
        return _id;
    }

    public void setId(int _id) {
        this._id = _id;
    }

    /** Código del Ministerio de Hacienda (CAT-008), igual al del antiguo municipio. */
    public String getCodigo() {
        return _codigo;
    }

    public void setCodigo(String _codigo) {
        this._codigo = _codigo;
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

    public Municipio getMunicipio() {
        return _municipio;
    }

    public void setMunicipio(Municipio _municipio) {
        this._municipio = _municipio;
    }

    @Override
    public String toString() {
        return _nombre;
    }
}
