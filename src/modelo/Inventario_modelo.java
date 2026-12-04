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
                        inventario.setCodigoBarras(Consulta.columna(resultado, "codbarras", String.class));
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
                        inventario.setCodigoBarras(Consulta.columna(resultado, "codbarras", String.class));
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

    /** Crea el producto con guardarproducto() (sus datos, precios, imagen y compatibles). */
    public boolean Registrar(Inventario pInventario) {
        return Guardar(null, pInventario, 0) != 0;
    }

    /** Guarda los cambios del producto con guardarproducto(). */
    public boolean Editar(Inventario pInventario) {
        return Guardar(null, pInventario, 0) != 0;
    }

    /**
     * Crea (id 0) o modifica un producto. Devuelve su código o 0 si la base lo rechazó (el motivo se
     * muestra al usuario). El producto nuevo queda con su código y código interno asignados.
     */
    public int Guardar(java.awt.Component padre, Inventario inv, int empleado) {
        JSONObject d = new JSONObject();
        d.put("id", inv.getId());
        d.put("nombre", inv.getArticulo().getNombre());
        d.put("descripcion", inv.getArticulo().getDescripcion() == null ? "" : inv.getArticulo().getDescripcion());
        d.put("principioactivo", inv.getArticulo().getPrincipioActivo() == null ? "" : inv.getArticulo().getPrincipioActivo());
        d.put("receta", inv.getArticulo().isRequiereReceta());
        d.put("codigo", inv.getCodigoInterno() == null ? "" : inv.getCodigoInterno());
        d.put("codigobarras", inv.getCodigoBarras() == null ? "" : inv.getCodigoBarras());
        d.put("categoria", inv.getCategoria() == null ? JSONObject.NULL : inv.getCategoria().getId());
        d.put("unidad", inv.getUnidad() == null ? JSONObject.NULL : inv.getUnidad().getId());
        d.put("bodega", inv.getBodega() == null ? JSONObject.NULL : inv.getBodega().getId());
        d.put("minimo", inv.getStockMin());
        d.put("maximo", inv.getStockMax());
        d.put("vencimiento", inv.getVencimiento() == null ? "" : inv.getVencimiento().toString());
        d.put("imagen", inv.getImagen() == null || inv.getImagen().getUrl() == null ? "" : inv.getImagen().getUrl());
        d.put("empleado", empleado);
        JSONArray precios = new JSONArray();
        if (inv.getPrecio() != null) {
            inv.getPrecio().forEach(p -> {
                JSONObject o = new JSONObject();
                if (p.getId() != 0) {
                    o.put("id", p.getId());
                }
                o.put("cant", p.getCantidad() == null ? "" : p.getCantidad().toPlainString());
                o.put("tipo", p.getTipo() == null ? "" : p.getTipo());
                precios.put(o);
            });
        }
        d.put("precios", precios);
        if (inv.getCompatibles() != null) {
            JSONArray compatibles = new JSONArray();
            inv.getCompatibles().stream().filter(Inventario::isEstado).map(Inventario::getId).distinct()
                    .forEach(compatibles::put);
            d.put("compatibles", compatibles);
        }
        try (java.sql.Connection conn = new Conexion().getConnection();
             java.sql.PreparedStatement ps = conn.prepareStatement("SELECT guardarproducto(?::json)")) {
            ps.setString(1, d.toString());
            try (ResultSet r = ps.executeQuery()) {
                r.next();
                inv.setId(r.getInt(1));
            }
            try (java.sql.PreparedStatement q = conn.prepareStatement("SELECT internalcod FROM inventario WHERE id = ?")) {
                q.setInt(1, inv.getId());
                try (ResultSet r = q.executeQuery()) {
                    if (r.next()) {
                        inv.setCodigoInterno(r.getString(1));
                    }
                }
            }
            return inv.getId();
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
            return 0;
        }
    }

    /** Productos activos cuyo código interno o código de barras es exactamente el texto. */
    public List<Inventario> BuscarCodigo(String texto) {
        List<Inventario> lista = new ArrayList<>();
        try {
            for (Object[] f : Consulta.filas("SELECT codinv FROM buscarcodigo(?)", texto)) {
                Inventario i = new Inventario();
                i.setId((Integer) f[0]);
                lista.add(ListarInventario(i));
            }
        } catch (SQLException ex) {
            // Base sin actualizar: se busca solo por el código interno.
            ListarInventarioCompleto().stream()
                    .filter(i -> i.isEstado() && i.getCodigoInterno() != null && i.getCodigoInterno().trim().equalsIgnoreCase(texto.trim()))
                    .forEach(lista::add);
        }
        return lista;
    }

    /**
     * Sustitutos con existencia de un producto: codinv, codigo, producto, principio activo, bodega,
     * existencia, precio, motivo (mismo producto en otra bodega, compatible o mismo principio activo).
     */
    public static List<Object[]> Sustitutos(int inventario) throws SQLException {
        return Consulta.filas("SELECT * FROM obtenersustitutos(?)", inventario);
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