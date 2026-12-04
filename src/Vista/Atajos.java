package Vista;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.AbstractAction;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/**
 * Teclas de función, doble clic y otros atajos para trabajar sin el ratón. Las teclas se
 * registran en la ventana completa: funcionan aunque el cursor esté en un campo o en una tabla.
 */
public final class Atajos {

    private Atajos() {
    }

    /**
     * Asocia una tecla (por ejemplo "F2", "ctrl S", "ESCAPE") a una acción de la ventana. Si alguna
     * tabla o lista de la ventana ya usaba esa tecla (la tabla usa F2 para editar y F8 para el
     * encabezado), la tecla de la ventana tiene prioridad.
     */
    public static void tecla(JComponent raiz, String tecla, Runnable accion) {
        KeyStroke ks = KeyStroke.getKeyStroke(tecla);
        if (ks == null) {
            throw new IllegalArgumentException("Tecla no válida: " + tecla);
        }
        String nombre = "atajo-" + tecla;
        AbstractAction a = new AbstractAction(nombre) {
            @Override
            public void actionPerformed(ActionEvent e) {
                accion.run();
            }
        };
        raiz.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(ks, nombre);
        raiz.getActionMap().put(nombre, a);
        sobrescribir(raiz, ks, nombre, a);
    }

    /** Las tablas, listas y combos de la ventana que ya usan la tecla la ceden a la ventana. */
    private static void sobrescribir(Container c, KeyStroke ks, String nombre, AbstractAction a) {
        for (Component h : c.getComponents()) {
            if (h instanceof JComponent j && !(h instanceof javax.swing.text.JTextComponent)) {
                for (int cond : new int[]{JComponent.WHEN_FOCUSED, JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT}) {
                    InputMap m = j.getInputMap(cond);
                    if (m != null && m.get(ks) != null) {
                        m.put(ks, nombre);
                        j.getActionMap().put(nombre, a);
                    }
                }
            }
            if (h instanceof Container hijo) {
                sobrescribir(hijo, ks, nombre, a);
            }
        }
    }

    /** Tecla que solo actúa cuando el foco está en ese componente (por ejemplo Supr en la tabla). */
    public static void teclaEn(JComponent comp, String tecla, Runnable accion) {
        KeyStroke ks = KeyStroke.getKeyStroke(tecla);
        String nombre = "atajo-local-" + tecla;
        comp.getInputMap(JComponent.WHEN_FOCUSED).put(ks, nombre);
        comp.getActionMap().put(nombre, new AbstractAction(nombre) {
            @Override
            public void actionPerformed(ActionEvent e) {
                accion.run();
            }
        });
    }

    /** Doble clic sobre una fila: la selecciona y ejecuta la acción. */
    public static void dobleClic(JTable t, Runnable accion) {
        t.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int fila = t.rowAtPoint(e.getPoint());
                    if (fila >= 0) {
                        t.setRowSelectionInterval(fila, fila);
                        accion.run();
                    }
                }
            }
        });
    }

    /** Enter en la tabla ejecuta la acción (en lugar de bajar a la fila siguiente). */
    public static void enterEnTabla(JTable t, Runnable accion) {
        KeyStroke enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
        AbstractAction a = new AbstractAction("elegir") {
            @Override
            public void actionPerformed(ActionEvent e) {
                accion.run();
            }
        };
        t.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(enter, "elegir");
        t.getInputMap(JComponent.WHEN_FOCUSED).put(enter, "elegir");
        t.getActionMap().put("elegir", a);
    }

    /**
     * Las flechas arriba/abajo (y Av Pág/Re Pág) en el campo de búsqueda mueven la fila
     * seleccionada de la tabla, sin dejar de escribir.
     */
    public static void flechasEnBusqueda(JTextField campo, JTable t) {
        mover(campo, t, "DOWN", 1);
        mover(campo, t, "UP", -1);
        mover(campo, t, "PAGE_DOWN", 10);
        mover(campo, t, "PAGE_UP", -10);
    }

    private static void mover(JTextField campo, JTable t, String tecla, int paso) {
        teclaEn(campo, tecla, () -> {
            int n = t.getRowCount();
            if (n == 0) {
                return;
            }
            int actual = t.getSelectedRow();
            int nueva = actual < 0 ? (paso > 0 ? 0 : n - 1) : Math.max(0, Math.min(n - 1, actual + paso));
            t.setRowSelectionInterval(nueva, nueva);
            t.scrollRectToVisible(t.getCellRect(nueva, 0, true));
        });
    }

    /** Esc cierra el diálogo (igual que la X de la ventana). */
    public static void escapeCierra(JDialog d, Runnable alCerrar) {
        tecla(d.getRootPane(), "ESCAPE", alCerrar != null ? alCerrar : () -> d.setVisible(false));
    }

    /** Ventana con la lista de teclas de una pantalla (F1). */
    public static void mostrarAyuda(Component padre, String titulo, String[][] teclas) {
        StringBuilder sb = new StringBuilder("<html><table cellpadding='3'>");
        for (String[] t : teclas) {
            sb.append("<tr><td><b>").append(t[0]).append("</b></td><td>").append(t[1]).append("</td></tr>");
        }
        sb.append("</table></html>");
        JOptionPane.showMessageDialog(padre, sb.toString(), titulo + " - teclas rápidas", JOptionPane.INFORMATION_MESSAGE);
    }

    /** Texto corto con las teclas, para mostrar en la parte de abajo o arriba de la pantalla. */
    public static String leyenda(String[][] teclas) {
        StringBuilder sb = new StringBuilder("<html>");
        for (int i = 0; i < teclas.length; i++) {
            if (i > 0) {
                sb.append(" &nbsp;·&nbsp; ");
            }
            sb.append("<b>").append(teclas[i][0]).append("</b> ").append(teclas[i][2]);
        }
        return sb.append("</html>").toString();
    }
}
