/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

import configuracion.Gestionar;
import entidades.Compra;
import java.sql.CallableStatement;
import java.sql.SQLException;
import javax.swing.JOptionPane;
import org.json.JSONArray;
import org.json.JSONObject;
import org.postgresql.util.PGobject;

/**
 *
 * @author dakrpastiursSennin
 */
public class Compra_modelo {

    public boolean Registrar(Compra pCompra) {
        boolean exito = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call registrarcompra(?,?,?,?,?,?) }")) {
            cmd.setString(1, pCompra.getNumFactura());
            cmd.setString(2, pCompra.getDescripcion());
            cmd.setBigDecimal(3, pCompra.getTotal());
            cmd.setInt(4, pCompra.getEmpleado().getId());
            cmd.setInt(5, pCompra.getProveedor().getId());
            JSONArray detalles_c = new JSONArray();
            pCompra.getDetalle().stream().forEach(detalle -> {
                JSONObject detalle_c = new JSONObject();
                detalle_c.put("idinv", detalle.getInventario().getId());
                detalle_c.put("cant", detalle.getCantidad());
                detalle_c.put("unidad", detalle.getInventario().getUnidad().getId());
                detalle_c.put("precio", detalle.getPrecio());
                detalle_c.put("imp", detalle.getImporte());
                if (detalle.getLote() != null && !detalle.getLote().isBlank()) {
                    detalle_c.put("lote", detalle.getLote().trim());
                }
                if (detalle.getVencimiento() != null) {
                    detalle_c.put("vence", detalle.getVencimiento().toString());
                }
                detalles_c.put(detalle_c);
            });
            PGobject detalles = new PGobject();
            detalles.setType("json");
            detalles.setValue(detalles_c.toString());
            cmd.setObject(6, detalles);
            cmd.execute();
            exito = true;
        } catch (SQLException ex) {
            // Factura repetida, cantidades inválidas, etc. llegan como aviso de la base.
            Errores.mostrar(null, ex);
        }
        return exito;
    }


    /** Compras registradas: {cod, factura, fecha, proveedor, usuario, total, activa, productos, motivo anulación}. */
    public java.util.List<Object[]> Listar() {
        java.util.List<Object[]> lista = new java.util.ArrayList<>();
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenercompras() }");
             java.sql.ResultSet r = cmd.executeQuery()) {
            while (r.next()) {
                lista.add(new Object[]{r.getLong("cod"), r.getString("nfactura"), r.getTimestamp("fecha"),
                    r.getString("proveedor"), r.getString("usuario"), r.getBigDecimal("total"),
                    r.getBoolean("activa"), r.getInt("productos"), r.getString("motivoanulacion")});
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return lista;
    }

    /** Detalle de una compra: {código, producto, unidad, cantidad, costo, importe}. */
    public java.util.List<Object[]> Detalle(long compra) {
        java.util.List<Object[]> lista = new java.util.ArrayList<>();
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenerdetallecompraconsulta(?) }")) {
            cmd.setLong(1, compra);
            try (java.sql.ResultSet r = cmd.executeQuery()) {
                while (r.next()) {
                    lista.add(new Object[]{r.getString("codigo"), r.getString("producto"), r.getString("unidad"),
                        r.getBigDecimal("cantidad"), r.getBigDecimal("costo"), r.getBigDecimal("importe")});
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return lista;
    }

    /** Anula la compra y retira de existencias lo que ingresó. */
    public boolean Anular(java.awt.Component padre, long compra, int empleado, String motivo) {
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call anularcompra(?, ?, ?) }")) {
            cmd.setLong(1, compra);
            cmd.setInt(2, empleado);
            cmd.setString(3, motivo);
            cmd.execute();
            return true;
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
            return false;
        }
    }
}