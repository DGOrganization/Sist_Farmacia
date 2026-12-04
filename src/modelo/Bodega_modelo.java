/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

import configuracion.Gestionar;
import entidades.Bodega;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;

/**
 *
 * @author dakrpastiursSennin
 */
public class Bodega_modelo {

    public List<Bodega> ListarBodegas() {
        List<Bodega> lista = new ArrayList<>();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerbodegas() }")) {
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        Bodega bodega = new Bodega();
                        bodega.setId(resultado.getInt("codigo"));
                        bodega.setNombre(resultado.getString("bodega"));
                        bodega.setDireccion(resultado.getString("dir"));
                        bodega.setEstado(resultado.getBoolean("est"));
                        lista.add(bodega);
                    }
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.ERROR_MESSAGE
            );
        }
        return lista;
    }

    public Bodega ListarBodega(Bodega pBodega) {
        Bodega bodega = new Bodega();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerbodega(?) }")) {
            cmd.setInt(1, pBodega.getId());
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        bodega.setId(resultado.getInt("codigo"));
                        bodega.setNombre(resultado.getString("bodega"));
                        bodega.setDireccion(resultado.getString("dir"));
                        bodega.setEstado(resultado.getBoolean("est"));
                    }
                }
            }
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.ERROR_MESSAGE
            );
        }
        return bodega;
    }

    // ---- 2026: administración de bodegas (Configuración > Bodegas) ----

    /** cod, nombre, ubicacion, activa, productos, unidades. */
    public static List<Object[]> Resumen() throws SQLException {
        return Consulta.filas("SELECT * FROM obtenerbodegasresumen()");
    }

    /** Crea (cod 0) o modifica una bodega y devuelve su código. */
    public static int Guardar(int cod, String nombre, String ubicacion) throws SQLException {
        return ((Number) Consulta.valor("SELECT guardarbodega(?, ?, ?)", cod, nombre, ubicacion)).intValue();
    }

    public static void Desactivar(int cod) throws SQLException {
        Consulta.filas("SELECT desactivarbodega(?)::text", cod);
    }

    /** codinv, codigo, producto, unidad, existencia, vencimiento de los productos con existencia. */
    public static List<Object[]> Inventario(int bodega) throws SQLException {
        return Consulta.filas("SELECT * FROM obtenerinventariobodega(?)", bodega);
    }
}
