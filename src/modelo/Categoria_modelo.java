/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

import configuracion.Gestionar;
import entidades.Categoria;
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
public class Categoria_modelo {

    public List<Categoria> ListarCategorias() {
        List<Categoria> lista = new ArrayList<>();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenercategorias() }")) {
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        Categoria categoria = new Categoria();
                        categoria.setId(resultado.getInt("codigo"));
                        categoria.setNombre(resultado.getString("categoria"));
                        categoria.setEstado(resultado.getBoolean("estado"));
                        lista.add(categoria);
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

    public Categoria ListarCategoria(Categoria pCategoria) {
        Categoria categoria = new Categoria();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenercategoria(?) }")) {
            cmd.setInt(1, pCategoria.getId());
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        categoria.setId(resultado.getInt("codigo"));
                        categoria.setNombre(resultado.getString("categoria"));
                        categoria.setEstado(resultado.getBoolean("estado"));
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
        return categoria;
    }
    
    public boolean Registrar(Categoria pCategoria) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call registrarcategoria(?) }")) {
            cmd.setString(1, pCategoria.getNombre());
            exito = cmd.execute();
        } catch (SQLException ex) {
            // Reglas del negocio (nombre repetido, categoría con productos) se muestran como aviso.
            Errores.mostrar(null, ex);
        }
        return exito;
    }
    
    public boolean Editar(Categoria pCategoria) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call editarcategoria(?,?) }")) {
            cmd.setString(1, pCategoria.getNombre());
            cmd.setInt(2, pCategoria.getId());
            exito = cmd.execute();
        } catch (SQLException ex) {
            // Reglas del negocio (nombre repetido, categoría con productos) se muestran como aviso.
            Errores.mostrar(null, ex);
        }
        return exito;
    }
    
    public boolean Eliminar(Categoria pCategoria) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call eliminarcategoria(?) }")) {
            cmd.setInt(1, pCategoria.getId());
            exito = cmd.execute();
        } catch (SQLException ex) {
            // Reglas del negocio (nombre repetido, categoría con productos) se muestran como aviso.
            Errores.mostrar(null, ex);
        }
        return exito;
    }

    /** Categorías activas con la cantidad de productos de cada una: {Categoria, Integer}. */
    public List<Object[]> ListarConProductos() {
        List<Object[]> lista = new ArrayList<>();
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenercategoriasproductos() }");
             ResultSet r = cmd.executeQuery()) {
            while (r.next()) {
                Categoria c = new Categoria();
                c.setId(r.getInt("cod"));
                c.setNombre(r.getString("nombre"));
                c.setEstado(true);
                lista.add(new Object[]{c, r.getInt("productos")});
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return lista;
    }

    /** Pasa todos los productos de una categoría a otra; devuelve cuántos se movieron o -1 si falló. */
    public int MoverProductos(java.awt.Component padre, Categoria origen, Categoria destino) {
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call movercategoria(?, ?) }")) {
            cmd.setInt(1, origen.getId());
            cmd.setInt(2, destino.getId());
            try (ResultSet r = cmd.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
            return -1;
        }
    }
}
