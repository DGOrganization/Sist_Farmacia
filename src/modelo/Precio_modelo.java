/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

import configuracion.Gestionar;
import entidades.Inventario;
import entidades.Precio;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;
import org.json.JSONArray;

/**
 *
 * @author dakrpastiursSennin
 */
public class Precio_modelo {

    public List<Precio> ListarPrecioInv(Inventario pInventario) {
        List<Precio> lista = new ArrayList<>();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerprecioinv(?) }")) {
            cmd.setInt(1, pInventario.getId());
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        Precio precio = new Precio();
                        precio.setId(resultado.getInt("codigo"));
                        precio.setCantidad(resultado.getBigDecimal("cant"));
                        precio.setTipo(resultado.getString("tipo"));
                        precio.setEstado(resultado.getBoolean("est"));
                        lista.add(precio);
                    }
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre") + " - " + this.getClass().getName(),
                    JOptionPane.ERROR_MESSAGE
            );
        }
        return lista;
    }


    // ---- 2026: actualización masiva de precios, exportación e importación del inventario ----

    /** idprecio, codinv, codigo, producto, categoria, bodega, tipo, precio, costo (última compra). */
    public static List<Object[]> Listar() throws SQLException {
        return Consulta.filas("SELECT * FROM obtenerpreciosproductos()");
    }

    /** cambios: [{"idprecio": 1, "precio": 2.75}, ...]. Devuelve cuántos precios cambiaron. */
    public static int Actualizar(int empleado, JSONArray cambios, String motivo) throws SQLException {
        return ((Number) Consulta.valor("SELECT actualizarprecios(?, ?::json, ?)", empleado, cambios.toString(), motivo))
                .intValue();
    }

    /** codinv, codigo, producto, descripcion, categoria, bodega, unidad, existencia, minimo, maximo, vencimiento, precios[]. */
    public static List<Object[]> Inventario() throws SQLException {
        return Consulta.filas("SELECT * FROM obtenerinventarioexportar()");
    }

    /**
     * Revisa (aplicar = false) o aplica la importación. Todo ocurre en una transacción: al revisar
     * siempre se deshace; al aplicar se confirma solo si ninguna fila tiene error.
     * Devuelve fila, codigo, producto, accion, detalle.
     */
    public static List<Object[]> Importar(int empleado, JSONArray filas, boolean aplicar) throws SQLException {
        try (Connection conn = new Conexion().getConnection()) {
            boolean auto = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                List<Object[]> r = Consulta.filas(conn, "SELECT * FROM importarinventario(?, ?::json)", empleado, filas.toString());
                boolean errores = r.stream().anyMatch(f -> "Error".equals(f[3]));
                if (aplicar && !errores) {
                    conn.commit();
                } else {
                    conn.rollback();
                }
                return r;
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(auto);
            }
        }
    }
}
