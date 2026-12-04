package Vista;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.sql.SQLException;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import modelo.Bodega_modelo;
import modelo.Errores;

/**
 * Configuración > Bodegas: crear, modificar y desactivar bodegas (sucursales o almacenes).
 * Una bodega con existencias no se desactiva: primero se trasladan sus productos.
 */
public class frmBodegas extends JInternalFrame {

    final JTable tabla = Ui.tabla(new String[]{"Código", "Bodega", "Ubicación", "Estado", "Productos", "Unidades"},
            new Class<?>[]{Integer.class, String.class, String.class, String.class, Integer.class, BigDecimal.class});

    public frmBodegas() {
        super("Bodegas", true, true, true, true);
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inventario16.png")));
        tabla.setName("tabla");
        add(Ui.fila(
                Ui.boton("Nueva", "add16.png", e -> editar(-1)),
                Ui.boton("Modificar", "edit16.png", e -> editar(Ui.seleccion(tabla))),
                Ui.boton("Desactivar", "del16.png", e -> desactivar()),
                Ui.boton("Actualizar", "refresh16.png", e -> cargar())), BorderLayout.NORTH);
        add(new JScrollPane(tabla), BorderLayout.CENTER);
        add(new JLabel("  Las bodegas desactivadas no aparecen al registrar productos ni traslados. Para reactivar una, modifíquela."),
                BorderLayout.SOUTH);
        tabla.getColumnModel().getColumn(2).setPreferredWidth(260);
        Ui.colorearFilas(tabla, f -> "Inactiva".equals(Ui.modelo(tabla).getValueAt(f, 3)) ? Color.GRAY : null);
        tabla.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    editar(Ui.seleccion(tabla));
                }
            }
        });
        setSize(800, 420);
        cargar();
    }

    void cargar() {
        DefaultTableModel m = Ui.modelo(tabla);
        m.setRowCount(0);
        try {
            for (Object[] f : Bodega_modelo.Resumen()) {
                m.addRow(new Object[]{f[0], f[1], f[2], Boolean.TRUE.equals(f[3]) ? "Activa" : "Inactiva", f[4], f[5]});
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }

    void editar(int fila) {
        DefaultTableModel m = Ui.modelo(tabla);
        boolean nueva = fila < 0;
        if (!nueva && fila >= m.getRowCount()) {
            return;
        }
        JTextField nombre = new JTextField(nueva ? "" : (String) m.getValueAt(fila, 1), 20);
        JTextField ubicacion = new JTextField(nueva ? "" : (String) m.getValueAt(fila, 2), 30);
        nombre.setName("txtNombre");
        ubicacion.setName("txtUbicacion");
        JPanel p = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 4, 4, 4);
        g.anchor = GridBagConstraints.WEST;
        g.gridx = 0; g.gridy = 0; p.add(new JLabel("Nombre (hasta 20 letras):"), g);
        g.gridx = 1; p.add(nombre, g);
        g.gridx = 0; g.gridy = 1; p.add(new JLabel("Ubicación / dirección:"), g);
        g.gridx = 1; p.add(ubicacion, g);
        if (!nueva && "Inactiva".equals(m.getValueAt(fila, 3))) {
            g.gridx = 0; g.gridy = 2; g.gridwidth = 2;
            p.add(new JLabel("Al guardar, la bodega se vuelve a activar."), g);
        }
        while (JOptionPane.showConfirmDialog(this, p, nueva ? "Nueva bodega" : "Modificar bodega",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                Bodega_modelo.Guardar(nueva ? 0 : (Integer) m.getValueAt(fila, 0), nombre.getText(), ubicacion.getText());
                cargar();
                return;
            } catch (SQLException ex) {
                Errores.mostrar(this, ex);
            }
        }
    }

    void desactivar() {
        int fila = Ui.seleccion(tabla);
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione la bodega que desea desactivar", Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        DefaultTableModel m = Ui.modelo(tabla);
        if (JOptionPane.showConfirmDialog(this, "¿Desactivar la bodega " + m.getValueAt(fila, 1) + "?", Ui.titulo(),
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            Bodega_modelo.Desactivar((Integer) m.getValueAt(fila, 0));
            cargar();
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }
}
