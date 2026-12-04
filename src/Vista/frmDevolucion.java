package Vista;

import configuracion.Terminal;
import impresion.Ticket;
import impresion.VistaPrevia;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
import javax.swing.JTextField;
import modelo.Consulta;
import modelo.Errores;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Consultas &gt; Ventas &gt; Devolución: el cliente regresa parte de lo que compró. Se elige la
 * cantidad de cada producto; la existencia vuelve al inventario (al mismo lote) y el efectivo sale
 * del turno abierto de la caja de este equipo.
 */
public class frmDevolucion extends JDialog {

    private static final int DEVOLVER = 6;

    private final long venta;
    private final String documento;
    private final JTable tabla = Ui.tabla(new String[]{"Código", "Producto", "Vendido", "Ya devuelto", "Disponible",
        "Precio", "A devolver", "Importe"}, new Class<?>[]{String.class, String.class, BigDecimal.class, BigDecimal.class,
        BigDecimal.class, BigDecimal.class, BigDecimal.class, BigDecimal.class}, DEVOLVER);
    private final JTextField txtMotivo = new JTextField(30);
    private final JLabel lblTotal = new JLabel("Total a devolver: $0.00");
    private final java.util.List<Integer> inventarios = new java.util.ArrayList<>();
    private Integer devolucion;

    public frmDevolucion(Component padre, long venta, String documento) {
        super(frmCambiarCaja.ventana(padre), "Devolución de " + documento, ModalityType.APPLICATION_MODAL);
        this.venta = venta;
        this.documento = documento;
        setName("frmDevolucion");
        tabla.setName("tblDevolucion");
        txtMotivo.setName("txtMotivo");
        lblTotal.setName("lblTotal");
        lblTotal.setFont(lblTotal.getFont().deriveFont(Font.BOLD, 14f));
        Ui.colorearFilas(tabla, f -> {
            BigDecimal d = (BigDecimal) Ui.modelo(tabla).getValueAt(f, DEVOLVER);
            return d != null && d.signum() > 0 ? Reportes.VERDE : null;
        });
        Ui.modelo(tabla).addTableModelListener(e -> {
            if (e.getColumn() == DEVOLVER) {
                recalcular();
            }
        });

        JButton todo = Ui.boton("Devolver todo lo disponible", "select24.png", e -> devolverTodo());
        todo.setName("btnTodo");
        JButton registrar = Ui.boton("Registrar devolución", "save24.png", e -> registrar());
        registrar.setName("btnRegistrar");
        JButton cancelar = Ui.boton("Cancelar", null, e -> dispose());
        cancelar.setName("btnCancelar");

        JPanel arriba = new JPanel(new BorderLayout());
        arriba.setBorder(BorderFactory.createEmptyBorder(8, 10, 4, 10));
        arriba.add(new JLabel("<html>Escriba en <b>A devolver</b> la cantidad que regresa el cliente. El efectivo sale de la"
                + " caja abierta de este equipo y los productos vuelven a la existencia (al lote del que salieron).</html>"),
                BorderLayout.CENTER);
        JPanel abajo = new JPanel(new BorderLayout());
        abajo.setBorder(BorderFactory.createEmptyBorder(4, 10, 6, 10));
        abajo.add(Ui.fila(new JLabel("Motivo:"), txtMotivo, todo), BorderLayout.NORTH);
        abajo.add(lblTotal, BorderLayout.WEST);
        abajo.add(Ui.fila(registrar, cancelar), BorderLayout.EAST);
        getContentPane().add(arriba, BorderLayout.NORTH);
        getContentPane().add(new JScrollPane(tabla), BorderLayout.CENTER);
        getContentPane().add(abajo, BorderLayout.SOUTH);
        cargar();
        setSize(900, 420);
        setLocationRelativeTo(padre);
    }

    /** Muestra el diálogo; devuelve el número de devolución registrada o null. */
    public static Integer mostrar(Component padre, long venta, String documento) {
        frmDevolucion d = new frmDevolucion(padre, venta, documento);
        d.setVisible(true);
        return d.devolucion;
    }

    private void cargar() {
        var m = Ui.modelo(tabla);
        m.setRowCount(0);
        inventarios.clear();
        try {
            for (Object[] f : Consulta.filas("SELECT codinv, codigo, producto, vendido, devuelto, disponible, precio "
                    + "FROM obtenerdetalledevolucion(?)", venta)) {
                inventarios.add(((Number) f[0]).intValue());
                m.addRow(new Object[]{f[1], f[2], Ui.numero(f[3]), Ui.numero(f[4]), Ui.numero(f[5]),
                    Ui.numero(f[6]).setScale(2, RoundingMode.HALF_UP), BigDecimal.ZERO, BigDecimal.ZERO});
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }

    private boolean recalculando;

    private void recalcular() {
        if (recalculando) {
            return;
        }
        recalculando = true;
        var m = Ui.modelo(tabla);
        BigDecimal total = BigDecimal.ZERO;
        for (int r = 0; r < m.getRowCount(); r++) {
            BigDecimal cant = Ui.numero(m.getValueAt(r, DEVOLVER));
            if (cant == null || cant.signum() < 0) {
                cant = BigDecimal.ZERO;
            }
            BigDecimal disp = (BigDecimal) m.getValueAt(r, 4);
            if (cant.compareTo(disp) > 0) {
                cant = disp;
            }
            m.setValueAt(cant, r, DEVOLVER);
            BigDecimal imp = cant.multiply((BigDecimal) m.getValueAt(r, 5)).setScale(2, RoundingMode.HALF_UP);
            m.setValueAt(imp, r, 7);
            total = total.add(imp);
        }
        lblTotal.setText("Total a devolver: $" + total.setScale(2, RoundingMode.HALF_UP).toPlainString());
        recalculando = false;
        tabla.repaint();
    }

    /** Cantidad a devolver de la fila (también la usan las pruebas). */
    public void setCantidad(int fila, BigDecimal cantidad) {
        Ui.modelo(tabla).setValueAt(cantidad, fila, DEVOLVER);
    }

    void devolverTodo() {
        var m = Ui.modelo(tabla);
        for (int r = 0; r < m.getRowCount(); r++) {
            m.setValueAt(m.getValueAt(r, 4), r, DEVOLVER);
        }
    }

    void registrar() {
        if (tabla.isEditing()) {
            tabla.getCellEditor().stopCellEditing();
        }
        var m = Ui.modelo(tabla);
        JSONArray detalles = new JSONArray();
        BigDecimal total = BigDecimal.ZERO;
        for (int r = 0; r < m.getRowCount(); r++) {
            BigDecimal cant = (BigDecimal) m.getValueAt(r, DEVOLVER);
            if (cant != null && cant.signum() > 0) {
                detalles.put(new JSONObject().put("idinv", inventarios.get(r)).put("cant", cant));
                total = total.add((BigDecimal) m.getValueAt(r, 7));
            }
        }
        if (detalles.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Escriba la cantidad a devolver de al menos un producto", getTitle(),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (txtMotivo.getText().isBlank()) {
            JOptionPane.showMessageDialog(this, "Escriba el motivo de la devolución", getTitle(), JOptionPane.WARNING_MESSAGE);
            txtMotivo.requestFocusInWindow();
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "¿Registrar la devolución y entregar $"
                + total.setScale(2, RoundingMode.HALF_UP).toPlainString() + " al cliente?", getTitle(),
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            org.postgresql.util.PGobject json = new org.postgresql.util.PGobject();
            json.setType("json");
            json.setValue(detalles.toString());
            Object cod = Consulta.valor("SELECT registrardevolucion(?, ?, ?, ?, ?)", venta,
                    frmMenu.usuarioActual.getEmpleado().getId(), txtMotivo.getText().trim(), json, Terminal.getCaja());
            devolucion = ((Number) cod).intValue();
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
            return;
        }
        Ticket t = ticket(total);
        Object[] opciones = {"Imprimir comprobante", "Cerrar"};
        int r = JOptionPane.showOptionDialog(this, "Devolución N° " + devolucion + " registrada.\nEntregue $"
                + total.setScale(2, RoundingMode.HALF_UP).toPlainString() + " al cliente.", getTitle(),
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, opciones, opciones[1]);
        if (r == 0) {
            VistaPrevia.mostrar(this, t);
        }
        dispose();
    }

    /** Comprobante de la devolución para el cliente (impresora de tickets). */
    private Ticket ticket(BigDecimal total) {
        Ticket t = new Ticket("Devolución " + devolucion);
        t.titulo(Ui.titulo());
        t.titulo("DEVOLUCIÓN N° " + devolucion);
        t.separador();
        t.fila("Documento", documento);
        t.fila("Fecha", LocalDateTime.now().format(Ui.FECHA_HORA));
        t.texto("Atendió: " + frmMenu.usuarioActual.getEmpleado());
        t.separador();
        var m = Ui.modelo(tabla);
        for (int r = 0; r < m.getRowCount(); r++) {
            BigDecimal cant = (BigDecimal) m.getValueAt(r, DEVOLVER);
            if (cant != null && cant.signum() > 0) {
                t.texto(cant.stripTrailingZeros().toPlainString() + " x " + m.getValueAt(r, 1));
                t.fila("", Ticket.dinero((BigDecimal) m.getValueAt(r, 7)));
            }
        }
        t.separador();
        t.fila("TOTAL DEVUELTO", Ticket.dinero(total.setScale(2, RoundingMode.HALF_UP)), true);
        t.texto("Motivo: " + txtMotivo.getText().trim());
        t.blanco();
        t.blanco();
        t.centro("_".repeat(Math.min(24, t.getColumnas())));
        t.centro("Recibió el cliente");
        return t;
    }

    public JTable getTabla() {
        return tabla;
    }

    public JTextField getMotivo() {
        return txtMotivo;
    }
}
