package modelo;

import configuracion.Gestionar;
import java.awt.Component;
import java.sql.SQLException;
import javax.swing.JOptionPane;

/** Muestra los errores de base de datos: las reglas del negocio como aviso, el resto como error técnico. */
public final class Errores {

    private Errores() {
    }

    /** SQLSTATE P0001: RAISE EXCEPTION de una función (por ejemplo "La caja está cerrada"). */
    public static boolean esReglaDeNegocio(SQLException ex) {
        return "P0001".equals(ex.getSQLState());
    }

    /** Texto del RAISE EXCEPTION sin el prefijo "ERROR:" ni el contexto de PL/pgSQL. */
    public static String mensaje(SQLException ex) {
        String m = ex.getMessage() == null ? "" : ex.getMessage();
        int salto = m.indexOf('\n');
        if (salto > 0) {
            m = m.substring(0, salto);
        }
        return m.replaceFirst("^ERROR:\\s*", "").trim();
    }

    public static void mostrar(Component padre, SQLException ex) {
        String titulo = new Gestionar().Leer("Empresa", "nombre");
        if (esReglaDeNegocio(ex)) {
            JOptionPane.showMessageDialog(padre, mensaje(ex), titulo, JOptionPane.WARNING_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(padre,
                    "No se pudo completar la operación debido al error:\n" + ex.getMessage()
                    + "\nFavor contacte al desarrollador",
                    titulo, JOptionPane.ERROR_MESSAGE);
        }
    }
}
