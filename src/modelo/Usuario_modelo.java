/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package modelo;

/**
 *
 * @author dakrpastiursSennin
 */
import configuracion.Gestionar;
import controlador.Nivel_controlador;
import entidades.Empleado;
import entidades.Nivel;
import entidades.Usuario;
import java.sql.CallableStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.ArrayList;
import javax.swing.JOptionPane;

public class Usuario_modelo {

    public boolean Login(Usuario pUsuario) {
        boolean validado = false;
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call login(?,?) }")) {
            cmd.setString(1, pUsuario.getUsername());
            cmd.setString(2, pUsuario.getPassword());
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    if (resultado.next()) {
                        validado = resultado.getBoolean(1);
                    }
                    resultado.close();
                }
            }
        } catch (SQLException ex) {
            // Mensaje orientado a la causa más común: base de datos inaccesible o mal configurada.
            java.nio.file.Path config = configuracion.ConfigConexion.archivoEnUso();
            String estado = ex.getSQLState() == null ? "" : ex.getSQLState();
            boolean sinConexion = estado.isEmpty() || estado.startsWith("08") || estado.startsWith("28")
                    || estado.startsWith("3D") || "42883".equals(estado) || "42P01".equals(estado);
            if (!sinConexion) {
                Errores.mostrar(null, ex);
                return false;
            }
            // Sin conexión, usuario o base inexistente, o base sin instalar (falta la función login):
            // se ofrece el asistente de base de datos.
            Object[] opciones = {"Configurar base de datos…", "Cerrar"};
            int r = JOptionPane.showOptionDialog(
                    null,
                    "No se pudo conectar con la base de datos " + configuracion.ConfigConexion.url() + "\n"
                    + Errores.mensaje(ex) + "\n\n"
                    + (config != null
                            ? "Configuración en: " + config.toAbsolutePath()
                            : "Todavía no hay configuración de conexión.")
                    + "\nEl asistente permite configurar la conexión y crear o actualizar la base de datos.",
                    new configuracion.Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.DEFAULT_OPTION, JOptionPane.ERROR_MESSAGE, null, opciones, opciones[0]);
            if (r == 0) {
                Vista.frmBaseDatos.mostrar(null);
            }
        }
        return validado;
    }

    public List<Usuario> ListarUsuarios() {
        List<Usuario> lista = new ArrayList<>();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerusuarios() }")) {
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        Usuario usuario = new Usuario();
                        usuario.setUsername(resultado.getString("nickname"));
                        usuario.setEmpleado(new Empleado_modelo().ListarEmpleado(new Empleado(resultado.getInt("idempleado"))));
                        usuario.setNivel(new Nivel_controlador().Obtener(new Nivel(resultado.getInt("idnivel")), true));
                        usuario.setEstado(resultado.getBoolean("estado"));
                        lista.add(usuario);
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

    public Usuario ListarUsuario(Usuario pUsuario) {
        Usuario usuario = new Usuario();
        try (
                java.sql.Connection conn = new Conexion().getConnection();
                CallableStatement cmd = conn.prepareCall("{ call obtenerusuario(?) }")) {
            cmd.setString(1, pUsuario.getUsername());
            if (cmd.execute()) {
                try (ResultSet resultado = cmd.getResultSet()) {
                    while (resultado.next()) {
                        usuario.setUsername(resultado.getString("nickname"));
                        usuario.setEmpleado(new Empleado_modelo().ListarEmpleado(new Empleado(resultado.getInt("idempleado"))));
                        usuario.setNivel(new Nivel_controlador().Obtener(new Nivel(resultado.getInt("idnivel")), true));
                        usuario.setEstado(resultado.getBoolean("estado"));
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
        return usuario;
    }

    /*public boolean Registrar(Usuario pUsuario){
        boolean exito = false;
        Conexion conn = new Conexion();
        try{
            if (conn.Conectar()) {
                CallableStatement cmd = conn.getConnection().prepareCall("{ call registrarusuario(?,?,?,?,?) }");
                cmd.setString(1, pUsuario.getUsername());
                cmd.setString(2, pUsuario.getPassword());
//                cmd.setString(3, pUsuario.getEmpleado().getNombre());
//                cmd.setString(4, pUsuario.getEmpleado().getApellidopaterno());
//                cmd.setString(5, pUsuario.getEmpleado().getApellidomaterno());
                exito = cmd.execute();
            }
        } catch(Exception ex){
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.ERROR_MESSAGE
            );
        } finally {
            conn.Desconectar();
        }
        return exito;
    }
    
    public boolean Editar(Usuario pUsuario){
        boolean exito = false;
        Conexion conn = new Conexion();
        try{
            if (conn.Conectar()) {
                CallableStatement cmd = conn.getConnection().prepareCall("{ call actualizarusuario(?,?,?,?,?,?) }");
//                cmd.setLong(1, pUsuario.getId());
//                cmd.setString(2, pUsuario.getUsername());
//                cmd.setString(3, pUsuario.getPassword());
//                cmd.setString(4, pUsuario.getEmpleado().getNombre());
//                cmd.setString(5, pUsuario.getEmpleado().getApellidopaterno());
//                cmd.setString(6, pUsuario.getEmpleado().getApellidomaterno());
                exito = cmd.execute();
            }
        } catch(Exception ex){
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.ERROR_MESSAGE
            );
        } finally {
            conn.Desconectar();
        }
        return exito;
    }
    
    public boolean Eliminar(Usuario pUsuario){
        boolean exito = false;
        Conexion conn = new Conexion();
        try{
            if (conn.Conectar()) {
                CallableStatement cmd = conn.getConnection().prepareCall("{ call eliminarusuario(?) }");
//                cmd.setLong(1, pUsuario.getId());
                exito = cmd.execute();
            }
        } catch(Exception ex){
            JOptionPane.showMessageDialog(
                    null,
                    "No se han cargado datos debido al error: \n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    new Gestionar().Leer("Empresa", "nombre"),
                    JOptionPane.ERROR_MESSAGE
            );
        } finally {
            conn.Desconectar();
        }
        return exito;
    }*/

    /** Usuario, nombre del empleado, rol y estado de todos los usuarios (para el listado). */
    public List<Object[]> ListarResumen() {
        List<Object[]> lista = new ArrayList<>();
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenerlistausuarios() }");
             ResultSet r = cmd.executeQuery()) {
            while (r.next()) {
                lista.add(new Object[]{r.getString("nickname"), r.getString("empleado"), r.getString("rol"),
                    r.getBoolean("estado") ? "Activo" : "Inactivo"});
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return lista;
    }

    /** Datos completos de un usuario y su empleado, para editarlo. */
    public Usuario ObtenerDatos(String nickname) {
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call obtenerdatosusuario(?) }")) {
            cmd.setString(1, nickname);
            try (ResultSet r = cmd.executeQuery()) {
                if (r.next()) {
                    Usuario u = new Usuario();
                    u.setUsername(r.getString("nickname"));
                    u.setEstado(r.getBoolean("estado"));
                    u.setNivel(new Nivel(r.getInt("nivel")));
                    Empleado e = new Empleado(r.getInt("empleado"));
                    e.setNombre(r.getString("nombre"));
                    e.setApellidoPaterno(r.getString("apellido1"));
                    e.setApellidoMaterno(r.getString("apellido2"));
                    e.setDui(r.getString("dui"));
                    e.setNit(r.getString("nit"));
                    e.setSexo(r.getString("sexo"));
                    e.setNacimiento(r.getDate("nacimiento"));
                    e.setDireccion(r.getString("direccion"));
                    e.setEmail(r.getString("email"));
                    if (r.getObject("distrito") != null) {
                        e.setDistrito(new Distrito_modelo().Buscar(r.getInt("distrito")));
                    }
                    u.setEmpleado(e);
                    u.setTelefono(r.getString("telefono"));
                    return u;
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(null, ex);
        }
        return null;
    }

    /** Crea (nuevo) o actualiza el usuario con los datos de su empleado. Clave vacía al editar = no cambiarla. */
    public boolean Guardar(java.awt.Component padre, Usuario u, boolean nuevo) {
        Empleado e = u.getEmpleado();
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call guardarusuario(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) }")) {
            cmd.setBoolean(1, nuevo);
            cmd.setString(2, u.getUsername());
            cmd.setString(3, u.getPassword());
            cmd.setInt(4, u.getNivel() == null ? 0 : u.getNivel().getId());
            cmd.setBoolean(5, u.isEstado());
            cmd.setString(6, e.getNombre());
            cmd.setString(7, e.getApellidoPaterno());
            cmd.setString(8, e.getApellidoMaterno());
            cmd.setString(9, e.getDui());
            cmd.setString(10, e.getNit());
            cmd.setString(11, e.getSexo());
            if (e.getNacimiento() == null) {
                cmd.setNull(12, java.sql.Types.DATE);
            } else {
                cmd.setDate(12, new java.sql.Date(e.getNacimiento().getTime()));
            }
            cmd.setString(13, e.getDireccion());
            cmd.setString(14, e.getEmail());
            if (e.getDistrito() == null) {
                cmd.setNull(15, java.sql.Types.INTEGER);
            } else {
                cmd.setInt(15, e.getDistrito().getId());
            }
            cmd.setString(16, u.getTelefono());
            cmd.execute();
            return true;
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
            return false;
        }
    }

    /** Borra el acceso del usuario (su empleado queda inactivo); no permite borrar el propio. */
    public boolean Eliminar(java.awt.Component padre, String nickname, String actual) {
        try (java.sql.Connection conn = new Conexion().getConnection();
             CallableStatement cmd = conn.prepareCall("{ call eliminarusuario(?, ?) }")) {
            cmd.setString(1, nickname);
            cmd.setString(2, actual);
            cmd.execute();
            return true;
        } catch (SQLException ex) {
            Errores.mostrar(padre, ex);
            return false;
        }
    }
}
