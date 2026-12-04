package Vista;

import java.awt.BorderLayout;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import javax.swing.JComboBox;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import modelo.Bodega_modelo;
import modelo.Errores;
import modelo.Traslado_modelo;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Procesos > Traslado entre Bodegas: envía productos de una bodega a otra (sale de una y entra en
 * la otra en el kárdex) y consulta el historial de traslados.
 */
public class frmTraslados extends JInternalFrame {

    /** Elemento de las listas de bodegas. */
    record Item(int id, String nombre) {
        @Override
        public String toString() {
            return nombre;
        }
    }

    final JComboBox<Item> cbOrigen = new JComboBox<>();
    final JComboBox<Item> cbDestino = new JComboBox<>();
    final JTextField txtBuscar = new JTextField(16);
    final JTextField txtComentario = new JTextField(36);
    final JLabel lblResumen = new JLabel(" ");
    /** Columna 0 (código de inventario) oculta. */
    final JTable tabla = Ui.tabla(new String[]{"Id", "Código", "Producto", "Unidad", "Existencia", "Vence", "Trasladar"},
            new Class<?>[]{Integer.class, String.class, String.class, String.class, BigDecimal.class,
                java.time.LocalDate.class, BigDecimal.class}, 6);
    final JTable historial = Ui.tabla(new String[]{"N°", "Fecha", "Origen", "Destino", "Usuario", "Productos", "Unidades", "Comentario"},
            new Class<?>[]{Integer.class, java.time.LocalDateTime.class, String.class, String.class, String.class,
                Integer.class, BigDecimal.class, String.class});
    final JTable detalle = Ui.tabla(new String[]{"Código", "Producto", "Unidad", "Cantidad"},
            new Class<?>[]{String.class, String.class, String.class, BigDecimal.class});
    final JTabbedPane pestanas = new JTabbedPane();
    private boolean cargando;

    public frmTraslados() {
        super("Traslado entre bodegas", true, true, true, true);
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inventario16.png")));
        cbOrigen.setName("cbOrigen");
        cbDestino.setName("cbDestino");
        txtComentario.setName("txtComentario");
        txtBuscar.setName("txtBuscar");
        tabla.setName("tabla");
        historial.setName("historial");
        detalle.setName("detalle");
        pestanas.setName("pestanas");

        JPanel nuevo = new JPanel(new BorderLayout());
        nuevo.add(Ui.fila(new JLabel("Desde la bodega:"), cbOrigen, new JLabel("   Hacia:"), cbDestino,
                new JLabel("   Buscar:"), txtBuscar), BorderLayout.NORTH);
        nuevo.add(new JScrollPane(tabla), BorderLayout.CENTER);
        JPanel abajo = new JPanel(new BorderLayout());
        abajo.add(Ui.fila(new JLabel("Comentario:"), txtComentario,
                Ui.boton("Registrar traslado", "save24.png", e -> registrar()),
                Ui.boton("Limpiar", "refresh16.png", e -> cargarInventario())), BorderLayout.WEST);
        lblResumen.setName("lblResumen");
        abajo.add(lblResumen, BorderLayout.EAST);
        nuevo.add(abajo, BorderLayout.SOUTH);
        tabla.removeColumn(tabla.getColumnModel().getColumn(0));
        tabla.getColumnModel().getColumn(1).setPreferredWidth(260);
        tabla.setToolTipText("Escriba en la columna Trasladar la cantidad que se envía");

        JPanel hist = new JPanel(new BorderLayout());
        hist.add(Ui.fila(Ui.boton("Actualizar", "refresh16.png", e -> cargarHistorial()),
                Ui.boton("Exportar a Excel", "excel24.png", e -> Excel.exportarTabla(this, historial, "Traslados", "Traslados"))),
                BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(historial), new JScrollPane(detalle));
        split.setResizeWeight(0.6);
        hist.add(split, BorderLayout.CENTER);
        Ui.cuandoSeleccione(historial, this::verDetalle);

        pestanas.addTab("Nuevo traslado", nuevo);
        pestanas.addTab("Historial", hist);
        pestanas.addChangeListener(e -> {
            if (pestanas.getSelectedIndex() == 1) {
                cargarHistorial();
            }
        });
        add(pestanas, BorderLayout.CENTER);

        cargarBodegas();
        cbOrigen.addActionListener(e -> {
            if (!cargando) {
                cargarInventario();
            }
        });
        Ui.filtrarAlEscribir(tabla, txtBuscar, () -> Ui.aplicarFiltro(tabla, txtBuscar.getText(), null, 1, 2));
        Ui.modelo(tabla).addTableModelListener(e -> {
            if (!cargando && e.getColumn() == 6 && e.getFirstRow() >= 0) {
                validarCantidad(e.getFirstRow());
            }
        });
        setSize(1000, 600);
        cargarInventario();
    }

    void cargarBodegas() {
        cargando = true;
        cbOrigen.removeAllItems();
        cbDestino.removeAllItems();
        try {
            for (Object[] f : Bodega_modelo.Resumen()) {
                if (Boolean.TRUE.equals(f[3])) {
                    Item it = new Item((Integer) f[0], (String) f[1]);
                    cbOrigen.addItem(it);
                    cbDestino.addItem(it);
                }
            }
            // Origen: la bodega con más productos; destino: otra distinta.
            int mejor = -1;
            BigDecimal max = BigDecimal.valueOf(-1);
            List<Object[]> r = Bodega_modelo.Resumen();
            for (Object[] f : r) {
                if (Boolean.TRUE.equals(f[3]) && ((BigDecimal) f[5]).compareTo(max) > 0) {
                    max = (BigDecimal) f[5];
                    mejor = (Integer) f[0];
                }
            }
            for (int i = 0; i < cbOrigen.getItemCount(); i++) {
                if (cbOrigen.getItemAt(i).id() == mejor) {
                    cbOrigen.setSelectedIndex(i);
                }
            }
            for (int i = 0; i < cbDestino.getItemCount(); i++) {
                if (cbDestino.getItemAt(i).id() != mejor) {
                    cbDestino.setSelectedIndex(i);
                    break;
                }
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
        cargando = false;
    }

    void cargarInventario() {
        cargando = true;
        DefaultTableModel m = Ui.modelo(tabla);
        m.setRowCount(0);
        Item origen = (Item) cbOrigen.getSelectedItem();
        if (origen != null) {
            try {
                for (Object[] f : Bodega_modelo.Inventario(origen.id())) {
                    m.addRow(new Object[]{f[0], f[1], f[2], f[3], f[4], Ui.fecha(f[5]), null});
                }
            } catch (SQLException ex) {
                Errores.mostrar(this, ex);
            }
        }
        txtComentario.setText("");
        cargando = false;
        resumir();
    }

    private void validarCantidad(int fila) {
        DefaultTableModel m = Ui.modelo(tabla);
        BigDecimal cant = (BigDecimal) m.getValueAt(fila, 6);
        BigDecimal existencia = (BigDecimal) m.getValueAt(fila, 4);
        String error = null;
        if (cant != null && cant.signum() < 0) {
            error = "La cantidad a trasladar debe ser mayor que cero";
        } else if (cant != null && cant.compareTo(existencia) > 0) {
            error = "No hay suficiente existencia de " + m.getValueAt(fila, 2) + ": hay " + existencia.stripTrailingZeros().toPlainString();
        }
        if (error != null) {
            cargando = true;
            m.setValueAt(null, fila, 6);
            cargando = false;
            JOptionPane.showMessageDialog(this, error, Ui.titulo(), JOptionPane.WARNING_MESSAGE);
        }
        resumir();
    }

    private JSONArray detalles() {
        JSONArray a = new JSONArray();
        DefaultTableModel m = Ui.modelo(tabla);
        for (int r = 0; r < m.getRowCount(); r++) {
            BigDecimal cant = (BigDecimal) m.getValueAt(r, 6);
            if (cant != null && cant.signum() > 0) {
                a.put(new JSONObject().put("idinv", m.getValueAt(r, 0)).put("cant", cant));
            }
        }
        return a;
    }

    private void resumir() {
        JSONArray a = detalles();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < a.length(); i++) {
            total = total.add(a.getJSONObject(i).getBigDecimal("cant"));
        }
        lblResumen.setText(a.length() + " productos, " + total.stripTrailingZeros().toPlainString() + " unidades a trasladar   ");
    }

    void registrar() {
        if (tabla.isEditing()) {
            tabla.getCellEditor().stopCellEditing();
        }
        Item origen = (Item) cbOrigen.getSelectedItem();
        Item destino = (Item) cbDestino.getSelectedItem();
        JSONArray d = detalles();
        if (origen == null || destino == null || origen.id() == destino.id()) {
            JOptionPane.showMessageDialog(this, "Elija bodegas de origen y destino distintas", Ui.titulo(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (d.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Escriba en la columna Trasladar la cantidad de cada producto que se envía",
                    Ui.titulo(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "¿Trasladar " + lblResumen.getText().trim().replace(" a trasladar", "")
                + "\nde " + origen + " a " + destino + "?", Ui.titulo(), JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            int n = Traslado_modelo.Registrar(origen.id(), destino.id(), frmMenu.usuarioActual.getEmpleado().getId(),
                    txtComentario.getText(), d);
            JOptionPane.showMessageDialog(this, "Traslado N° " + n + " registrado", Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            cargarInventario();
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }

    void cargarHistorial() {
        DefaultTableModel m = Ui.modelo(historial);
        m.setRowCount(0);
        Ui.modelo(detalle).setRowCount(0);
        try {
            for (Object[] f : Traslado_modelo.Listar()) {
                m.addRow(new Object[]{f[0], Ui.fechaHora(f[1]), f[2], f[3], f[4], f[5], f[6], f[7]});
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }

    void verDetalle(int fila) {
        DefaultTableModel d = Ui.modelo(detalle);
        d.setRowCount(0);
        if (fila < 0) {
            return;
        }
        try {
            for (Object[] f : Traslado_modelo.Detalle((Integer) Ui.modelo(historial).getValueAt(fila, 0))) {
                d.addRow(f);
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }
}
