/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

import configuracion.Gestionar;
import controlador.Cliente_controlador;
import entidades.Cliente;
import entidades.Empleado;
import entidades.Tipo_Venta;
import entidades.Venta;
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
public class Venta_modelo {

    public boolean Registrar(Venta pVenta) {
        boolean exito = false;
        try (
            java.sql.Connection conn = new Conexion().getConnection();
            CallableStatement cmd = conn.prepareCall(pVenta.getReceta() == null
                    ? "{ call registrarventa(?,?,?,?,?,?,?,?,?,?,?,?) }" : "{ call registrarventa(?,?,?,?,?,?,?,?,?,?,?,?,?::json) }")){
            cmd.setInt(1, pVenta.getCliente().getId());
            cmd.setInt(2, pVenta.getEmpleado().getId());
            cmd.setBigDecimal(3, pVenta.getTotal());
            cmd.setBigDecimal(4, pVenta.getCambio());
            if (pVenta.getObservacion().isEmpty()) {
                cmd.setNull(5, java.sql.Types.LONGVARCHAR);
            } else {
                cmd.setString(5, pVenta.getObservacion());
            }
            cmd.setString(6, pVenta.getLetras());
            JSONArray detalles_v = new JSONArray();
            pVenta.getDetalle().stream().forEach(detalle -> {
                JSONObject detalle_v = new JSONObject();
                detalle_v.put("idinv", detalle.getInventario().getId());
                detalle_v.put("cant", detalle.getCantidad());
                detalle_v.put("unidad", detalle.getInventario().getUnidad().getId());
                detalle_v.put("precio", detalle.getPrecio());
                detalle_v.put("imp", detalle.getImporte());
                detalle_v.put("descpor", detalle.getDescuento());
                detalles_v.put(detalle_v);
            });
            PGobject detalles = new PGobject();
            detalles.setType("json");
            detalles.setValue(detalles_v.toString());
            cmd.setObject(7, detalles);

            if (pVenta.getSubtotal().compareTo(BigDecimal.ZERO) == 0) {
                cmd.setNull(8, java.sql.Types.NUMERIC);
            } else {
                cmd.setBigDecimal(8, pVenta.getSubtotal());
            }

            if (pVenta.getIva().compareTo(BigDecimal.ZERO) == 0) {
                cmd.setNull(9, java.sql.Types.NUMERIC);
            } else {
                cmd.setBigDecimal(9, pVenta.getIva());
            }
            
            cmd.setString(10, pVenta.getNFactura());
            cmd.setLong(11, pVenta.getTipo().getId());
            // La venta queda en el turno abierto de la caja de este equipo.
            cmd.setInt(12, configuracion.Terminal.getCaja());
            if (pVenta.getReceta() != null) {
                cmd.setString(13, pVenta.getReceta().toString());
            }
            try (ResultSet r = cmd.executeQuery()) {
                if (r.next()) {
                    pVenta.setId(r.getLong(1));
                    pVenta.setEstado(true);
                    exito = true;
                }
            }
            // El ticket sin número lo numera la base: se lee para imprimirlo.
            try (java.sql.PreparedStatement ps = conn.prepareStatement("SELECT numerodocumento(?)")) {
                ps.setLong(1, pVenta.getId());
                try (ResultSet r = ps.executeQuery()) {
                    if (r.next()) {
                        pVenta.setNFactura(r.getString(1));
                    }
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return exito;
    }

    public List<Venta> ListarVentas() {
        List<Venta> lista = new ArrayList<>();
        try (
            java.sql.Connection conn = new Conexion().getConnection();
            CallableStatement cmd = conn.prepareCall("{ call obtenerventas() }")){
            if (cmd.execute()) {
                try(ResultSet resultado = cmd.getResultSet()){
                while (resultado.next()) {
                    lista.add(leer(resultado));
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
    
    /** Una venta de obtenerventas() con su cliente, empleado, tipo y detalle. */
    private Venta leer(ResultSet resultado) throws SQLException {
        Venta venta = new Venta();
        venta.setId(resultado.getLong("cod"));
        // Sin cliente = venta a consumidor final.
        Cliente cliente = resultado.getObject("cliente") == null ? new Cliente()
                : new Cliente_controlador().Obtener(new Cliente(resultado.getInt("cliente")));
        if (resultado.getInt("tipo") == 3) {
            new Cliente_modelo().CargarDatosFiscales(cliente);
        }
        venta.setCliente(cliente);
        venta.setEmpleado(new Empleado_modelo().ListarEmpleado(new Empleado(resultado.getInt("empleado"))));
        venta.setTotal(resultado.getBigDecimal("tot"));
        venta.setCambio(resultado.getBigDecimal("camb"));
        venta.setObservacion(resultado.getObject("comentario") == null ? "No hay observaciones" : resultado.getString("comentario"));
        venta.setLetras(resultado.getString("ltr"));
        venta.setSubtotal(resultado.getBigDecimal("subtot"));
        venta.setIva(resultado.getBigDecimal("iva"));
        venta.setNFactura(resultado.getObject("nfact") == null ? "Ticket" : resultado.getString("nfact"));
        venta.setFecha(resultado.getTimestamp("fecha"));
        venta.setTipo(new Tipo_Venta_modelo().ListarTipoVenta(new Tipo_Venta(resultado.getInt("tipo"))));
        venta.setEstado(resultado.getBoolean("estado"));
        venta.setDetalle(new DetalleVenta_modelo().ObtenerDetalleVenta(venta));
        return venta;
    }

    /** Una venta por su código (para reimprimirla), o null. */
    public Venta ObtenerVenta(long id) {
        try (java.sql.Connection conn = new Conexion().getConnection();
             java.sql.PreparedStatement ps = conn.prepareStatement("SELECT * FROM obtenerventas() WHERE cod = ?")) {
            ps.setLong(1, id);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? leer(r) : null;
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
            return null;
        }
    }

    /** Última venta vigente registrada en la caja (0 si no hay). */
    public long UltimaVenta(int caja) throws SQLException {
        Object v = Consulta.valor("SELECT ultimaventa(?::int)", caja > 0 ? caja : null);
        return v == null ? 0 : ((Number) v).longValue();
    }

    public boolean Anular(Venta pVenta) {
        boolean exito = false;
        try (
            java.sql.Connection conn = new Conexion().getConnection();
            CallableStatement cmd = conn.prepareCall("{ call anularventas(?) }")){
            cmd.setLong(1, pVenta.getId());
            cmd.execute();
            exito = true;
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return exito;
    }
    

    /** Número sugerido para el siguiente documento de ese tipo (último + 1). */
    public String SiguienteNumero(int tipo) {
        try (java.sql.Connection conn = new Conexion().getConnection();
             java.sql.PreparedStatement ps = conn.prepareStatement("SELECT siguientenumerodocumento(?)")) {
            ps.setLong(1, tipo);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? r.getString(1) : "";
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
            return "";
        }
    }
}
