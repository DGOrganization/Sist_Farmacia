package modelo;

import java.sql.SQLException;
import java.util.List;
import org.json.JSONArray;

/** Traslados de productos entre bodegas. */
public final class Traslado_modelo {

    private Traslado_modelo() {
    }

    /** detalles: [{"idinv": 2, "cant": 5}, ...]. Devuelve el número de traslado. */
    public static int Registrar(int origen, int destino, int empleado, String comentario, JSONArray detalles)
            throws SQLException {
        return ((Number) Consulta.valor("SELECT registrartraslado(?, ?, ?, ?, ?::json)",
                origen, destino, empleado, comentario, detalles.toString())).intValue();
    }

    /** cod, fecha, origen, destino, usuario, productos, unidades, comentario. */
    public static List<Object[]> Listar() throws SQLException {
        return Consulta.filas("SELECT * FROM obtenertraslados()");
    }

    /** codigo, producto, unidad, cantidad. */
    public static List<Object[]> Detalle(int cod) throws SQLException {
        return Consulta.filas("SELECT * FROM obtenerdetalletraslado(?)", cod);
    }
}
