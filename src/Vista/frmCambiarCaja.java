package Vista;

import configuracion.Terminal;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.sql.SQLException;
import java.time.LocalDateTime;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import modelo.Consulta;
import modelo.Errores;

/**
 * Inicio &gt; Cambiar de Caja: elige en qué caja vende este equipo (se guarda en Terminal.properties)
 * y, con permiso de Caja, permite agregar cajas nuevas.
 */
public class frmCambiarCaja extends JDialog {

    private final JTable tabla = Ui.tabla(new String[]{"N°", "Caja", "Estado", "Abierta desde", "Abierta por"},
            new Class<?>[]{Integer.class, String.class, String.class, LocalDateTime.class, String.class});
    private final JLabel lblActual = new JLabel();
    private boolean cambiada;

    public frmCambiarCaja(Component padre, boolean puedeCrear) {
        super(ventana(padre), "Cambiar de caja", ModalityType.APPLICATION_MODAL);
        setName("frmCambiarCaja");
        tabla.setName("tblCajas");
        lblActual.setName("lblCajaActual");
        lblActual.setFont(lblActual.getFont().deriveFont(Font.BOLD));
        Ui.colorearFilas(tabla, fila -> "Abierta".equals(Ui.modelo(tabla).getValueAt(fila, 2)) ? Reportes.VERDE : null);
        tabla.getColumnModel().getColumn(0).setMaxWidth(50);

        JButton usar = Ui.boton("Usar esta caja", "okay16.png", e -> usar());
        usar.setName("btnUsar");
        JButton nueva = Ui.boton("Nueva caja…", "add16.png", e -> nueva());
        nueva.setName("btnNueva");
        nueva.setVisible(puedeCrear);
        JButton cancelar = Ui.boton("Cancelar", null, e -> dispose());
        cancelar.setName("btnCancelar");
        tabla.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    usar();
                }
            }
        });

        JPanel arriba = new JPanel(new BorderLayout());
        arriba.setBorder(BorderFactory.createEmptyBorder(8, 10, 4, 10));
        arriba.add(new JLabel("<html>Elija la caja en la que venderá <b>este equipo</b>. Cada caja lleva sus propios"
                + " turnos y cortes; la elección se guarda solo en esta computadora.</html>"), BorderLayout.CENTER);
        arriba.add(lblActual, BorderLayout.SOUTH);
        JPanel abajo = new JPanel(new BorderLayout());
        abajo.add(Ui.fila(nueva), BorderLayout.WEST);
        abajo.add(Ui.fila(usar, cancelar), BorderLayout.EAST);
        getContentPane().add(arriba, BorderLayout.NORTH);
        getContentPane().add(new JScrollPane(tabla), BorderLayout.CENTER);
        getContentPane().add(abajo, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(usar);
        cargar();
        setSize(620, 340);
        setLocationRelativeTo(padre);
    }

    /** Muestra el diálogo; devuelve verdadero si se cambió de caja. */
    public static boolean mostrar(Component padre, boolean puedeCrear) {
        frmCambiarCaja d = new frmCambiarCaja(padre, puedeCrear);
        d.setVisible(true);
        return d.cambiada;
    }

    public final void cargar() {
        var m = Ui.modelo(tabla);
        m.setRowCount(0);
        int actual = Terminal.getCaja();
        String nombreActual = "Caja " + actual + " (no existe: elija otra)";
        try {
            for (Object[] f : Consulta.filas("SELECT codigo, nombre, turno, apertura, empleado FROM estadocajas()")) {
                int cod = ((Number) f[0]).intValue();
                m.addRow(new Object[]{cod, f[1], f[2] == null ? "Cerrada" : "Abierta", Ui.fechaHora(f[3]), f[4]});
                if (cod == actual) {
                    nombreActual = (String) f[1];
                    tabla.getSelectionModel().setSelectionInterval(m.getRowCount() - 1, m.getRowCount() - 1);
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
        lblActual.setText("Caja actual de este equipo: " + nombreActual);
    }

    private void usar() {
        int fila = Ui.seleccion(tabla);
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione una caja", getTitle(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        int cod = (Integer) Ui.modelo(tabla).getValueAt(fila, 0);
        if (cod != Terminal.getCaja()) {
            Terminal.setCaja(cod);
            cambiada = true;
        }
        dispose();
    }

    private void nueva() {
        String nombre = JOptionPane.showInputDialog(this, "Nombre de la caja nueva:", getTitle(), JOptionPane.QUESTION_MESSAGE);
        if (nombre == null || nombre.isBlank()) {
            return;
        }
        try {
            Object cod = Consulta.valor("SELECT guardarcaja(?)", nombre.trim());
            cargar();
            for (int r = 0; r < tabla.getRowCount(); r++) {
                if (cod != null && cod.equals(tabla.getValueAt(r, 0))) {
                    tabla.getSelectionModel().setSelectionInterval(r, r);
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }

    /** Ventana dueña de un diálogo a partir de cualquier componente. */
    static java.awt.Window ventana(Component c) {
        return c == null ? null : c instanceof java.awt.Window w ? w : javax.swing.SwingUtilities.getWindowAncestor(c);
    }
}
