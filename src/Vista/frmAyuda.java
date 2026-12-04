package Vista;

import configuracion.Carpeta;
import configuracion.Version;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.io.IOException;
import java.sql.SQLException;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.event.HyperlinkEvent;
import modelo.Consulta;

/** Menú Ayuda: manual de usuario, verificación de actualizaciones y "Acerca de". */
public final class frmAyuda {

    private frmAyuda() {
    }

    /** Manual de usuario (HTML incluido en el programa) con índice navegable. */
    public static JDialog manual(Component padre) {
        JDialog d = new JDialog(frmCambiarCaja.ventana(padre), "Manual de usuario", JDialog.ModalityType.MODELESS);
        d.setName("dlgManual");
        JEditorPane texto = new JEditorPane();
        texto.setName("txtManual");
        texto.setEditable(false);
        try {
            texto.setPage(frmAyuda.class.getResource("/ayuda/manual.html"));
        } catch (IOException | NullPointerException ex) {
            texto.setContentType("text/plain");
            texto.setText("No se encontró el manual en el programa: " + ex.getMessage());
        }
        texto.addHyperlinkListener(e -> {
            if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED && e.getDescription() != null
                    && e.getDescription().startsWith("#")) {
                texto.scrollToReference(e.getDescription().substring(1));
            }
        });
        JButton cerrar = Ui.boton("Cerrar", null, e -> d.dispose());
        d.getContentPane().add(new JScrollPane(texto), BorderLayout.CENTER);
        d.getContentPane().add(Ui.fila(cerrar), BorderLayout.SOUTH);
        d.setSize(new Dimension(820, 640));
        d.setLocationRelativeTo(padre);
        d.setVisible(true);
        return d;
    }

    /** Versión de las funciones instaladas en la base de datos, o null si es anterior a 2026.12. */
    public static String versionBaseDatos() throws SQLException {
        Object existe = Consulta.valor("SELECT to_regprocedure('public.versionbd()') IS NOT NULL");
        if (!Boolean.TRUE.equals(existe)) {
            return null;
        }
        return (String) Consulta.valor("SELECT versionbd()");
    }

    /** Verdadero si la base de datos tiene la versión de funciones que espera el programa. */
    public static boolean baseDatosAlDia() {
        try {
            String v = versionBaseDatos();
            return v != null && v.compareTo(Version.BASE_DATOS) >= 0;
        } catch (SQLException ex) {
            return true; // sin conexión no se puede saber; los errores de conexión se avisan en otro lado
        }
    }

    /** Ayuda &gt; Actualizaciones: compara la base de datos con el programa y ofrece actualizarla. */
    public static void actualizaciones(Component padre) {
        String version;
        try {
            version = versionBaseDatos();
        } catch (SQLException ex) {
            modelo.Errores.mostrar(padre, ex);
            return;
        }
        boolean alDia = version != null && version.compareTo(Version.BASE_DATOS) >= 0;
        String msg = "<html><b>Programa:</b> versión " + Version.aplicacion()
                + "<br><b>Base de datos:</b> funciones " + (version == null ? "anteriores a " + Version.BASE_DATOS : version)
                + " (el programa necesita " + Version.BASE_DATOS + ")<br><br>"
                + (alDia ? "La base de datos está al día."
                        : "<font color='#C62828'><b>La base de datos necesita actualizarse.</b></font><br>"
                        + "Algunas opciones del menú (reportes, lotes, devoluciones…) pueden aparecer desactivadas o fallar.<br>"
                        + "La actualización no borra datos. Se recomienda hacer un respaldo antes.")
                + "<br><br>Para instalar una versión nueva del programa, descargue el instalador y ejecútelo:<br>"
                + "los datos y la configuración se conservan.</html>";
        if (alDia) {
            JOptionPane.showMessageDialog(padre, msg, "Actualizaciones", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Object[] opciones = {"Actualizar base de datos…", "Cerrar"};
        int r = JOptionPane.showOptionDialog(padre, msg, "Actualizaciones", JOptionPane.DEFAULT_OPTION,
                JOptionPane.WARNING_MESSAGE, null, opciones, opciones[0]);
        if (r == 0) {
            frmBaseDatos.mostrar(padre);
        }
    }

    /** Ayuda &gt; Acerca De: versión, empresa, Java, servidor y carpeta de datos. */
    public static void acercaDe(Component padre) {
        String servidor;
        try {
            servidor = String.valueOf(Consulta.valor("SELECT current_database() || ' en PostgreSQL ' || current_setting('server_version')"));
        } catch (SQLException ex) {
            servidor = "sin conexión";
        }
        JPanel p = new JPanel(new BorderLayout(14, 0));
        p.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        java.net.URL icono = frmAyuda.class.getResource("/Iconos/registration-128.png");
        if (icono != null) {
            p.add(new JLabel(new ImageIcon(icono)), BorderLayout.WEST);
        }
        JLabel info = new JLabel("<html><font size='+2'><b>Sistema de Farmacia</b></font><br>"
                + "Punto de venta, inventario, caja y reportes<br><br>"
                + "<b>Versión:</b> " + Version.aplicacion() + " (base de datos " + Version.BASE_DATOS + ")<br>"
                + "<b>Empresa:</b> " + Ui.titulo() + "<br>"
                + "<b>Base de datos:</b> " + servidor + "<br>"
                + "<b>Java:</b> " + System.getProperty("java.version") + " (" + System.getProperty("os.name") + ")<br>"
                + "<b>Carpeta de datos:</b> " + Carpeta.datos() + "<br><br>"
                + "Desarrollado en 2017; modernizado en 2026.</html>");
        info.setFont(info.getFont().deriveFont(Font.PLAIN));
        p.add(info, BorderLayout.CENTER);
        JOptionPane.showMessageDialog(padre, p, "Acerca de", JOptionPane.PLAIN_MESSAGE);
    }
}
