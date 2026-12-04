package modelo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Llamadas sencillas a las funciones de la base de datos para las pantallas nuevas (2026):
 * cada fila del resultado se devuelve como Object[] en el orden de las columnas.
 */
public final class Consulta {

    private Consulta() {
    }

    public static List<Object[]> filas(String sql, Object... parametros) throws SQLException {
        try (Connection conn = new Conexion().getConnection()) {
            return filas(conn, sql, parametros);
        }
    }

    public static List<Object[]> filas(Connection conn, String sql, Object... parametros) throws SQLException {
        List<Object[]> lista = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setObject(i + 1, parametros[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                while (rs.next()) {
                    Object[] fila = new Object[md.getColumnCount()];
                    for (int c = 0; c < fila.length; c++) {
                        Object v = rs.getObject(c + 1);
                        if (v instanceof java.sql.Array a) {
                            v = a.getArray();
                        }
                        fila[c] = v;
                    }
                    lista.add(fila);
                }
            }
        }
        return lista;
    }

    /**
     * Valor de una columna que puede no existir (columnas agregadas por una versión nueva del script
     * de la base de datos): null si la consulta no la trae.
     */
    public static <T> T columna(java.sql.ResultSet rs, String nombre, Class<T> tipo) {
        try {
            rs.findColumn(nombre);
            return rs.getObject(nombre, tipo);
        } catch (SQLException ex) {
            return null;
        }
    }

    /** Primera columna de la primera fila (o null). */
    public static Object valor(String sql, Object... parametros) throws SQLException {
        List<Object[]> l = filas(sql, parametros);
        return l.isEmpty() ? null : l.get(0)[0];
    }
}
