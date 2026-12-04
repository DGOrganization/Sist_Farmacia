package Vista;

import java.awt.BorderLayout;
import java.awt.Color;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.TreeSet;
import javax.swing.JComboBox;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;
import modelo.Errores;
import modelo.Precio_modelo;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Procesos > Actualización de Precios: cambia muchos precios a la vez (porcentaje, monto,
 * margen sobre el costo o precio fijo, con redondeo), muestra el resultado antes de guardar y
 * avisa de los precios que quedan por debajo del último costo de compra. Cada cambio queda en
 * el historial de precios.
 */
public class frmActualizarPrecios extends JInternalFrame {

    static final String[] MODOS = {"Aumentar %", "Disminuir %", "Sumar monto $", "Restar monto $",
        "Margen % sobre el costo", "Precio fijo $"};
    static final String[] REDONDEOS = {"Sin redondeo", "0.05", "0.10", "0.25", "0.50", "1.00"};
    static final int C_ID = 0, C_COSTO = 6, C_ACTUAL = 7, C_NUEVO = 8, C_CAMBIO = 9;

    final JComboBox<String> cbCategoria = new JComboBox<>();
    final JComboBox<String> cbBodega = new JComboBox<>();
    final JComboBox<String> cbTipo = new JComboBox<>();
    final JTextField txtBuscar = new JTextField(14);
    final JComboBox<String> cbModo = new JComboBox<>(MODOS);
    final JTextField txtValor = new JTextField(6);
    final JComboBox<String> cbRedondeo = new JComboBox<>(REDONDEOS);
    final JLabel lblResumen = new JLabel(" ");
    final JTable tabla = Ui.tabla(new String[]{"Id", "Código", "Producto", "Categoría", "Bodega", "Precio",
        "Último costo", "Precio actual", "Precio nuevo", "Cambio %"},
            new Class<?>[]{Integer.class, String.class, String.class, String.class, String.class, String.class,
                BigDecimal.class, BigDecimal.class, BigDecimal.class, BigDecimal.class}, C_NUEVO);
    private boolean cargando;

    public frmActualizarPrecios() {
        super("Actualización de precios", true, true, true, true);
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/price16.png")));
        cbCategoria.setName("cbCategoria");
        cbBodega.setName("cbBodega");
        cbTipo.setName("cbTipo");
        txtBuscar.setName("txtBuscar");
        cbModo.setName("cbModo");
        txtValor.setName("txtValor");
        cbRedondeo.setName("cbRedondeo");
        tabla.setName("tabla");
        lblResumen.setName("lblResumen");
        tabla.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);

        JPanel arriba = new JPanel(new BorderLayout());
        arriba.add(Ui.fila(new JLabel("Categoría:"), cbCategoria, new JLabel("  Bodega:"), cbBodega,
                new JLabel("  Precio:"), cbTipo, new JLabel("  Buscar:"), txtBuscar), BorderLayout.NORTH);
        arriba.add(Ui.fila(new JLabel("Cambio:"), cbModo, txtValor, new JLabel("  Redondear hacia arriba a:"), cbRedondeo,
                Ui.boton("Calcular", "calculator24.png", e -> calcular()),
                Ui.boton("Deshacer cálculo", "back24.png", e -> deshacer())), BorderLayout.SOUTH);
        add(arriba, BorderLayout.NORTH);
        add(new JScrollPane(tabla), BorderLayout.CENTER);
        JPanel abajo = new JPanel(new BorderLayout());
        abajo.add(lblResumen, BorderLayout.WEST);
        abajo.add(Ui.fila(Ui.boton("Exportar a Excel", "excel24.png", e -> Excel.exportarTabla(this, tabla, "Precios", "Precios")),
                Ui.boton("Guardar cambios", "save24.png", e -> guardar())), BorderLayout.EAST);
        add(abajo, BorderLayout.SOUTH);

        tabla.removeColumn(tabla.getColumnModel().getColumn(C_ID));
        tabla.getColumnModel().getColumn(1).setPreferredWidth(240);
        tabla.setToolTipText("Escriba el precio nuevo, o seleccione filas y use Calcular. Calcular se aplica a las "
                + "filas seleccionadas, o a todas las que se ven si no hay selección.");
        Ui.colorearFilas(tabla, f -> {
            DefaultTableModel m = Ui.modelo(tabla);
            BigDecimal nuevo = (BigDecimal) m.getValueAt(f, C_NUEVO);
            BigDecimal costo = (BigDecimal) m.getValueAt(f, C_COSTO);
            if (nuevo == null) {
                return null;
            }
            if (costo != null && nuevo.compareTo(costo) < 0) {
                return new Color(0xE5, 0x39, 0x35);
            }
            return nuevo.compareTo((BigDecimal) m.getValueAt(f, C_ACTUAL)) != 0 ? new Color(0x43, 0xA0, 0x47) : null;
        });
        Ui.modelo(tabla).addTableModelListener(e -> {
            if (!cargando && e.getColumn() == C_NUEVO && e.getFirstRow() >= 0) {
                cargando = true;
                actualizarCambio(e.getFirstRow());
                cargando = false;
                resumir();
            }
        });
        java.awt.event.ActionListener filtro = e -> {
            if (!cargando) {
                filtrar();
            }
        };
        cbCategoria.addActionListener(filtro);
        cbBodega.addActionListener(filtro);
        cbTipo.addActionListener(filtro);
        Ui.filtrarAlEscribir(tabla, txtBuscar, this::filtrar);
        setSize(1100, 620);
        cargar();
    }

    void cargar() {
        cargando = true;
        DefaultTableModel m = Ui.modelo(tabla);
        m.setRowCount(0);
        TreeSet<String> cats = new TreeSet<>(), bods = new TreeSet<>(), tipos = new TreeSet<>();
        try {
            for (Object[] f : Precio_modelo.Listar()) {
                m.addRow(new Object[]{f[0], f[2], f[3], f[4], f[5], f[6], f[8], f[7], null, null});
                cats.add((String) f[4]);
                bods.add((String) f[5]);
                tipos.add((String) f[6]);
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
        llenar(cbCategoria, "Todas las categorías", cats);
        llenar(cbBodega, "Todas las bodegas", bods);
        llenar(cbTipo, "Todos los precios", tipos);
        cargando = false;
        filtrar();
    }

    private static void llenar(JComboBox<String> cb, String todos, TreeSet<String> valores) {
        Object antes = cb.getSelectedItem();
        cb.removeAllItems();
        cb.addItem(todos);
        valores.forEach(cb::addItem);
        if (antes != null && valores.contains(antes.toString())) {
            cb.setSelectedItem(antes);
        }
    }

    void filtrar() {
        DefaultTableModel m = Ui.modelo(tabla);
        Ui.aplicarFiltro(tabla, txtBuscar.getText(), f -> coincide(cbCategoria, m.getValueAt(f, 3))
                && coincide(cbBodega, m.getValueAt(f, 4)) && coincide(cbTipo, m.getValueAt(f, 5)), 1, 2);
        resumir();
    }

    private static boolean coincide(JComboBox<String> cb, Object valor) {
        return cb.getSelectedIndex() <= 0 || cb.getSelectedItem().equals(valor);
    }

    /** Aplica el cambio a las filas seleccionadas o, si no hay selección, a todas las visibles. */
    void calcular() {
        BigDecimal valor = Ui.numero(txtValor.getText());
        int modo = cbModo.getSelectedIndex();
        if (valor == null || valor.signum() < 0 || (modo == 5 && valor.signum() == 0)) {
            JOptionPane.showMessageDialog(this, "Escriba un valor válido para el cambio", Ui.titulo(), JOptionPane.WARNING_MESSAGE);
            return;
        }
        int[] filas = tabla.getSelectedRows();
        if (filas.length <= 1) {
            filas = new int[tabla.getRowCount()];
            for (int i = 0; i < filas.length; i++) {
                filas[i] = i;
            }
        }
        BigDecimal paso = cbRedondeo.getSelectedIndex() == 0 ? null : new BigDecimal((String) cbRedondeo.getSelectedItem());
        DefaultTableModel m = Ui.modelo(tabla);
        int sinCosto = 0;
        cargando = true;
        for (int v : filas) {
            int f = tabla.convertRowIndexToModel(v);
            BigDecimal actual = (BigDecimal) m.getValueAt(f, C_ACTUAL);
            BigDecimal costo = (BigDecimal) m.getValueAt(f, C_COSTO);
            BigDecimal pct = valor.divide(BigDecimal.valueOf(100));
            BigDecimal nuevo = switch (modo) {
                case 0 -> actual.multiply(BigDecimal.ONE.add(pct));
                case 1 -> actual.multiply(BigDecimal.ONE.subtract(pct));
                case 2 -> actual.add(valor);
                case 3 -> actual.subtract(valor);
                case 4 -> costo == null ? null : costo.multiply(BigDecimal.ONE.add(pct));
                default -> valor;
            };
            if (nuevo == null) {
                sinCosto++;
                continue;
            }
            if (paso != null) {
                nuevo = nuevo.divide(paso, 0, RoundingMode.CEILING).multiply(paso);
            }
            nuevo = nuevo.setScale(2, RoundingMode.HALF_UP);
            m.setValueAt(nuevo, f, C_NUEVO);
            actualizarCambio(f);
        }
        cargando = false;
        m.fireTableDataChanged();
        resumir();
        if (sinCosto > 0) {
            JOptionPane.showMessageDialog(this, sinCosto + " productos no tienen compras registradas (sin costo) y no se calcularon",
                    Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void actualizarCambio(int f) {
        DefaultTableModel m = Ui.modelo(tabla);
        BigDecimal actual = (BigDecimal) m.getValueAt(f, C_ACTUAL);
        BigDecimal nuevo = (BigDecimal) m.getValueAt(f, C_NUEVO);
        m.setValueAt(nuevo == null || actual.signum() == 0 ? null
                : nuevo.subtract(actual).multiply(BigDecimal.valueOf(100)).divide(actual, 2, RoundingMode.HALF_UP), f, C_CAMBIO);
    }

    void deshacer() {
        cargando = true;
        DefaultTableModel m = Ui.modelo(tabla);
        for (int f = 0; f < m.getRowCount(); f++) {
            m.setValueAt(null, f, C_NUEVO);
            m.setValueAt(null, f, C_CAMBIO);
        }
        cargando = false;
        resumir();
    }

    private void resumir() {
        DefaultTableModel m = Ui.modelo(tabla);
        int cambios = 0, bajoCosto = 0;
        for (int f = 0; f < m.getRowCount(); f++) {
            BigDecimal nuevo = (BigDecimal) m.getValueAt(f, C_NUEVO);
            if (nuevo != null && nuevo.compareTo((BigDecimal) m.getValueAt(f, C_ACTUAL)) != 0) {
                cambios++;
                BigDecimal costo = (BigDecimal) m.getValueAt(f, C_COSTO);
                if (costo != null && nuevo.compareTo(costo) < 0) {
                    bajoCosto++;
                }
            }
        }
        lblResumen.setText("  " + tabla.getRowCount() + " precios en la lista · " + cambios + " por cambiar"
                + (bajoCosto > 0 ? " · " + bajoCosto + " por debajo del costo" : ""));
    }

    void guardar() {
        if (tabla.isEditing()) {
            tabla.getCellEditor().stopCellEditing();
        }
        DefaultTableModel m = Ui.modelo(tabla);
        JSONArray cambios = new JSONArray();
        int bajoCosto = 0;
        for (int f = 0; f < m.getRowCount(); f++) {
            BigDecimal nuevo = (BigDecimal) m.getValueAt(f, C_NUEVO);
            if (nuevo != null && nuevo.compareTo((BigDecimal) m.getValueAt(f, C_ACTUAL)) != 0) {
                if (nuevo.signum() <= 0) {
                    JOptionPane.showMessageDialog(this, "El precio de " + m.getValueAt(f, 2) + " debe ser mayor que cero",
                            Ui.titulo(), JOptionPane.WARNING_MESSAGE);
                    return;
                }
                BigDecimal costo = (BigDecimal) m.getValueAt(f, C_COSTO);
                if (costo != null && nuevo.compareTo(costo) < 0) {
                    bajoCosto++;
                }
                cambios.put(new JSONObject().put("idprecio", m.getValueAt(f, C_ID)).put("precio", nuevo));
            }
        }
        if (cambios.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No hay precios nuevos que guardar", Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (bajoCosto > 0 && JOptionPane.showConfirmDialog(this, bajoCosto + " precios quedan por debajo del último costo de compra"
                + " (en rojo).\n¿Guardar de todos modos?", Ui.titulo(), JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE)
                != JOptionPane.YES_OPTION) {
            return;
        }
        Object motivo = JOptionPane.showInputDialog(this, "Se cambiarán " + cambios.length() + " precios.\nMotivo del cambio:",
                Ui.titulo(), JOptionPane.QUESTION_MESSAGE, null, null, "Actualización de precios");
        if (motivo == null) {
            return;
        }
        try {
            int n = Precio_modelo.Actualizar(frmMenu.usuarioActual.getEmpleado().getId(), cambios, motivo.toString());
            JOptionPane.showMessageDialog(this, "Se actualizaron " + n + " precios", Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            cargar();
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }
}
