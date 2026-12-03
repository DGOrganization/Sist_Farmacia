/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

import configuracion.Gestionar;
import controlador.Articulo_controlador;
import controlador.Bodega_controlador;
import controlador.Categoria_controlador;
import controlador.Imagen_controlador;
import controlador.Precio_controlador;
import controlador.Unidad_controlador;
import entidades.Inventario;
import entidades.Articulo;
import entidades.Bodega;
import entidades.Categoria;
import entidades.Unidad;
import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JOptionPane;
import org.json.JSONArray;
import org.json.JSONObject;
import org.postgresql.util.PGobject;

/**
 *
 * @author dakrpastiursSennin
 */
public class Inventario_modelo {

    public List<Inventario> ListarInventarioCompleto() {
        List<Inventario> lista = new ArrayList<>();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerinventarios() }")) {
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        Inventario inventario = new Inventario();
                        inventario.setId(resultado.getInt("codigo"));
                        inventario.setArticulo(new Articulo_controlador().Obtener(new Articulo(resultado.getInt("articulo"))));
                        inventario.setCategoria(new Categoria_controlador().Obtener(new Categoria(resultado.getInt("categoria"))));
                        inventario.setUnidad(new Unidad_controlador().Obtener(new Unidad(resultado.getInt("unidad"))));
                        inventario.setEstado(resultado.getBoolean("est"));
                        inventario.setStock(resultado.getBigDecimal("stck"));
                        inventario.setStockMin(resultado.getInt("stckmin"));
                        inventario.setStockMax(resultado.getInt("stckmax"));
                        inventario.setPrecio(new Precio_controlador().Obtener(inventario));
                        inventario.setVencimiento(resultado.getDate("vencimiento"));
                        inventario.setBodega(new Bodega_controlador().Obtener(new Bodega(resultado.getInt("bodega"))));
                        inventario.setImagen(new Imagen_controlador().Obtener(inventario));
                        inventario.setCompatibles(new Compatible_modelo().ListarCompatibles(inventario));
                        inventario.setCodigoInterno(resultado.getString("intcod"));
                        lista.add(inventario);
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

    public Inventario ListarInventario(Inventario pInventario) {
        Inventario inventario = new Inventario();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerinventario(?) }")) {
            cmd.setInt(1, pInventario.getId());
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        inventario.setId(resultado.getInt("codigo"));
                        inventario.setArticulo(new Articulo_controlador().Obtener(new Articulo(resultado.getInt("articulo"))));
                        inventario.setCategoria(new Categoria_controlador().Obtener(new Categoria(resultado.getInt("categoria"))));
                        inventario.setUnidad(new Unidad_controlador().Obtener(new Unidad(resultado.getInt("unidad"))));
                        inventario.setEstado(resultado.getBoolean("est"));
                        inventario.setStock(resultado.getBigDecimal("stck"));
                        inventario.setStockMin(resultado.getInt("stckmin"));
                        inventario.setStockMax(resultado.getInt("stckmax"));
                        inventario.setPrecio(new Precio_modelo().ListarPrecioInv(inventario));
                        inventario.setVencimiento(resultado.getDate("vencimiento"));
                        inventario.setBodega(new Bodega_controlador().Obtener(new Bodega(resultado.getInt("bodega"))));
                        inventario.setImagen(new Imagen_controlador().Obtener(inventario));
                        inventario.setCompatibles(new Compatible_modelo().ListarCompatibles(inventario));
                        inventario.setCodigoInterno(resultado.getString("intcod"));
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
        return inventario;
    }

    public boolean Registrar(Inventario pInventario) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call registrarinventario(?,?,?,?,?,?,?,?,?,?,?) }")) {
            if (pInventario.getArticulo().getDescripcion().isEmpty()) {
                cmd.setNull(2, java.sql.Types.LONGNVARCHAR);
            } else {
                cmd.setString(2, pInventario.getArticulo().getDescripcion());
            }
            cmd.setInt(3, pInventario.getUnidad().getId());
            cmd.setInt(4, pInventario.getCategoria().getId());
            cmd.setInt(5, pInventario.getBodega().getId());
            if (pInventario.getStockMin() == 0) {
                cmd.setNull(6, java.sql.Types.INTEGER);
            } else {
                cmd.setInt(6, pInventario.getStockMin());
            }
            if (pInventario.getStockMax() == 0) {
                cmd.setNull(7, java.sql.Types.INTEGER);
            } else {
                cmd.setInt(7, pInventario.getStockMax());
            }
            JSONArray precios = new JSONArray();
            pInventario.getPrecio().stream().forEach(datos -> {
                JSONObject precio = new JSONObject();
                precio.put("cant", datos.getCantidad());
                precios.put(precio);
            });
            PGobject invprecios = new PGobject();
            invprecios.setType("json");
            invprecios.setValue(precios.toString());
            cmd.setObject(9, invprecios);
            if (pInventario.getImagen().getUrl().isEmpty()) {
                cmd.setNull(10, java.sql.Types.LONGVARCHAR);
            } else {
                cmd.setString(10, pInventario.getImagen().getUrl());
            }
            if (pInventario.getCompatibles().isEmpty()) {
                cmd.setNull(11, java.sql.Types.LONGVARCHAR, "json");
            } else {
                JSONArray compatibles = new JSONArray();
                pInventario.getCompatibles().stream().forEach(datos -> {
                    JSONObject compatible = new JSONObject();
                    compatible.put("codcomp", datos.getId());
                    compatible.put("est", datos.isEstado());
                    compatibles.put(compatible);
                });
                PGobject invcompatible = new PGobject();
                invcompatible.setType("json");
                invcompatible.setValue(compatibles.toString());
                cmd.setObject(11, invcompatible);
            }
            exito = cmd.execute();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre") + " - " + this.getClass().getName(),
                    JOptionPane.ERROR_MESSAGE
            );
        }
        return exito;
    }

    public boolean Editar(Inventario pInventario) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call editarinventario(?,?,?,?,?,?,?,?,?,?,?,?) }")) {
            cmd.setString(1, pInventario.getArticulo().getNombre());
            if (pInventario.getArticulo().getDescripcion().isEmpty()) {
                cmd.setNull(2, java.sql.Types.LONGNVARCHAR);
            } else {
                cmd.setString(2, pInventario.getArticulo().getDescripcion());
            }
            cmd.setInt(3, pInventario.getUnidad().getId());
            cmd.setInt(4, pInventario.getCategoria().getId());
            cmd.setInt(5, pInventario.getBodega().getId());
            if (pInventario.getStockMin() == 0) {
                cmd.setNull(6, java.sql.Types.INTEGER);
            } else {
                cmd.setInt(6, pInventario.getStockMin());
            }
            if (pInventario.getStockMax() == 0) {
                cmd.setNull(7, java.sql.Types.INTEGER);
            } else {
                cmd.setInt(7, pInventario.getStockMax());
            }
            cmd.setDate(8, pInventario.getVencimiento());
            JSONArray precios = new JSONArray();
            pInventario.getPrecio().stream().forEach(datos -> {
                JSONObject precio = new JSONObject();
                precio.put("idp", datos.getId());
                precio.put("cant", datos.getCantidad().toString());
                precios.put(precio);
            });
            PGobject invprecios = new PGobject();
            invprecios.setType("json");
            invprecios.setValue(precios.toString());
            cmd.setObject(9, invprecios);
            if (pInventario.getImagen().getUrl() == null || pInventario.getImagen().getUrl().isEmpty()) {
                cmd.setNull(10, java.sql.Types.LONGVARCHAR);
            } else {
                cmd.setString(10, pInventario.getImagen().getUrl());
            }
            cmd.setInt(11, pInventario.getId());

            if (pInventario.getCompatibles().isEmpty()) {
                cmd.setNull(12, java.sql.Types.LONGVARCHAR, "json");
            } else {
                JSONArray compatibles = new JSONArray();
                pInventario.getCompatibles().stream().forEach(datos -> {
                    JSONObject compatible = new JSONObject();
                    compatible.put("codcomp", datos.getId());
                    compatible.put("est", datos.isEstado());
                    compatibles.put(compatible);
                });
                PGobject invcompatible = new PGobject();
                invcompatible.setType("json");
                invcompatible.setValue(compatibles.toString());
                cmd.setObject(12, invcompatible);
            }
            exito = cmd.execute();

        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre") + " - " + this.getClass().getName(),
                    JOptionPane.ERROR_MESSAGE
            );
        }
        return exito;
    }

    public boolean CambiarStock(Inventario pInventario,BigDecimal Diff, String Comentario) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call editarstockinventario(?,?,?) }")) {
            cmd.setInt(1, pInventario.getId());
            cmd.setBigDecimal(2, Diff);
            cmd.setString(3, Comentario);
            exito = cmd.execute();

        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre") + " - " + this.getClass().getName(),
                    JOptionPane.ERROR_MESSAGE
            );
        }
        return exito;
    }

    public boolean Eliminar(Inventario pInventario) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call eliminarinventario(?) }")) {
            cmd.setInt(1, pInventario.getId());
            exito = cmd.execute();
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre") + " - " + this.getClass().getName(),
                    JOptionPane.ERROR_MESSAGE
            );
        }
        return exito;
    }

    /**
     * Ajuste manual de existencias. cambio positivo = entrada, negativo = salida.
     * Devuelve la existencia nueva, o null si la base lo rechazó (ya se avisó al usuario).
     */
    public BigDecimal Ajustar(java.awt.Component padre, int inventario, BigDecimal cambio, String motivo, int empleado, String origen) {
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call ajustarinventario(?, ?, ?, ?, ?) }")) {
            cmd.setInt(1, inventario);
            cmd.setBigDecimal(2, cambio);
            cmd.setString(3, motivo);
            cmd.setInt(4, empleado);
            cmd.setString(5, origen);
            try (ResultSet r = cmd.executeQuery()) {
                return r.next() ? r.getBigDecimal(1) : null;
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
            return null;
        }
    }

    /** Productos para el conteo físico: {codinv, código, producto, categoría, bodega, unidad, existencia}. */
    public List<Object[]> ListarConteo(String orden) {
        List<Object[]> lista = new ArrayList<>();
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenerinventarioconteo(?) }")) {
            cmd.setString(1, orden);
            try (ResultSet r = cmd.executeQuery()) {
                while (r.next()) {
                    lista.add(new Object[]{r.getInt("codinv"), r.getString("codigo"), r.getString("producto"),
                        r.getString("categoria"), r.getString("bodega"), r.getString("unidad"), r.getBigDecimal("existencia")});
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return lista;
    }

    /** Aplica el conteo físico {codinv -> cantidad contada}. Devuelve cuántos productos se ajustaron, o -1. */
    public int RegistrarConteo(java.awt.Component padre, int empleado, java.util.Map<Integer, BigDecimal> conteo, String motivo) {
        org.json.JSONArray arr = new org.json.JSONArray();
        conteo.forEach((inv, cant) -> arr.put(new org.json.JSONObject().put("idinv", inv).put("cantidad", cant)));
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call registrarconteo(?, ?, ?) }")) {
            cmd.setInt(1, empleado);
            org.postgresql.util.PGobject json = new org.postgresql.util.PGobject();
            json.setType("json");
            json.setValue(arr.toString());
            cmd.setObject(2, json);
            cmd.setString(3, motivo);
            try (ResultSet r = cmd.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
            return -1;
        }
    }

    /** Historial de ajustes: {fecha, producto, categoría, anterior, cambio, nueva, motivo, origen, usuario}. */
    public List<Object[]> ListarAjustes() {
        List<Object[]> lista = new ArrayList<>();
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenerajustes() }");
             ResultSet r = cmd.executeQuery()) {
            while (r.next()) {
                lista.add(new Object[]{r.getTimestamp("fecha"), r.getString("producto"), r.getString("categoria"),
                    r.getBigDecimal("anterior"), r.getBigDecimal("cambio"), r.getBigDecimal("nueva"),
                    r.getString("motivo"), r.getString("origen"), r.getString("usuario")});
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return lista;
    }
}