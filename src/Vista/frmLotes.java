package Vista;

import java.awt.BorderLayout;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import modelo.Alerta_modelo;
import modelo.Consulta;
import modelo.Errores;

/**
 * Consultas &gt; Lotes y Vencimientos: existencia de cada lote, cuándo vence y su trazabilidad
 * (de qué compra vino y en qué ventas salió).
 */
public class frmLotes extends JInternalFrame {

    private static final String[] COLUMNAS = {"N°", "Código", "Producto", "Bodega", "Lote", "Vence", "Días",
        "Existencia", "Ingresado", "Vendido", "Ingreso", "Factura", "Proveedor"};
    private static final Class<?>[] TIPOS = {Integer.class, String.class, String.class, String.class, String.class,
        LocalDate.class, Integer.class, BigDecimal.class, BigDecimal.class, BigDecimal.class, LocalDateTime.class,
        String.class, String.class};

    private final JTable tabla = Ui.tabla(COLUMNAS, TIPOS);
    private final JTextField txtBuscar = new JTextField(18);
    private final JCheckBox chkConExistencia = new JCheckBox("Solo lotes con existencia", true);
    private final JLabel lblResumen = new JLabel(" ");

    public frmLotes() {
        super("Lotes y vencimientos", true, true, true, true);
        setName("frmLotes");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        tabla.setName("tblLotes");
        txtBuscar.setName("txtBuscar");
        chkConExistencia.setName("chkConExistencia");
        lblResumen.setName("lblResumen");
        tabla.getColumnModel().getColumn(0).setMaxWidth(50);
        int dias = Alerta_modelo.diasAviso();
        Ui.colorearFilas(tabla, fila -> {
            Object d = Ui.modelo(tabla).getValueAt(fila, 6);
            BigDecimal ex = (BigDecimal) Ui.modelo(tabla).getValueAt(fila, 7);
            if (!(d instanceof Integer n) || ex == null || ex.signum() <= 0) {
                return null;
            }
            return n < 0 ? Reportes.ROJO : n <= dias ? Reportes.NARANJA : null;
        });
        Ui.filtrarAlEscribir(tabla, txtBuscar, () -> Ui.aplicarFiltro(tabla, txtBuscar.getText(), null));
        chkConExistencia.addActionListener(e -> cargar());
        tabla.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    trazabilidad();
                }
            }
        });

        JButton ver = Ui.boton("Movimientos del lote", "historial24.png", e -> trazabilidad());
        ver.setName("btnMovimientos");
        JButton excel = Ui.boton("Exportar a Excel", "excel24.png",
                e -> Excel.exportarTabla(this, tabla, "Lotes", "Lotes_y_vencimientos"));
        excel.setName("btnExcel");
        JButton actualizar = Ui.boton("Actualizar", "refresh24.png", e -> cargar());
        JPanel arriba = Ui.fila(new JLabel("Buscar:"), txtBuscar, chkConExistencia, actualizar);
        JPanel abajo = new JPanel(new BorderLayout());
        abajo.add(lblResumen, BorderLayout.CENTER);
        abajo.add(Ui.fila(ver, excel), BorderLayout.EAST);
        JLabel ayuda = new JLabel("  Rojo: vencido · Naranja: vence en " + dias + " días o menos. "
                + "Al vender sale primero el lote que vence antes. Doble clic: ventas y entradas del lote.");
        JPanel norte = new JPanel(new BorderLayout());
        norte.add(arriba, BorderLayout.NORTH);
        norte.add(ayuda, BorderLayout.SOUTH);
        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(norte, BorderLayout.NORTH);
        getContentPane().add(new JScrollPane(tabla), BorderLayout.CENTER);
        getContentPane().add(abajo, BorderLayout.SOUTH);
        cargar();
        setSize(1100, 560);
    }

    public final void cargar() {
        var m = Ui.modelo(tabla);
        m.setRowCount(0);
        int vencidos = 0;
        BigDecimal unidades = BigDecimal.ZERO;
        try {
            for (Object[] f : Consulta.filas("SELECT codlote, codigo, producto, bodega, lote, vencimiento, diasvence, existencia,"
                    + " ingresado, vendido, ingreso, factura, proveedor FROM obtenerlotes(?)", chkConExistencia.isSelected())) {
                BigDecimal ex = Ui.numero(f[7]);
                Integer dias = f[6] == null ? null : ((Number) f[6]).intValue();
                m.addRow(new Object[]{((Number) f[0]).intValue(), f[1], f[2], f[3], f[4], Ui.fecha(f[5]), dias, ex,
                    Ui.numero(f[8]), Ui.numero(f[9]), Ui.fechaHora(f[10]), f[11], f[12]});
                if (dias != null && dias < 0 && ex.signum() > 0) {
                    vencidos++;
                }
                unidades = unidades.add(ex);
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
        lblResumen.setText(m.getRowCount() + " lotes · " + unidades.stripTrailingZeros().toPlainString() + " unidades"
                + (vencidos > 0 ? " · " + vencidos + " vencidos con existencia" : ""));
        Ui.aplicarFiltro(tabla, txtBuscar.getText(), null);
    }

    /** Entradas y salidas del lote seleccionado, con la venta y el cliente. */
    public JDialog trazabilidad() {
        int fila = Ui.seleccion(tabla);
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione un lote", getTitle(), JOptionPane.WARNING_MESSAGE);
            return null;
        }
        var m = Ui.modelo(tabla);
        int lote = (Integer) m.getValueAt(fila, 0);
        JTable t = Ui.tabla(new String[]{"Fecha", "Movimiento", "Documento", "Cliente", "Entrada", "Salida"},
                new Class<?>[]{LocalDateTime.class, String.class, String.class, String.class, BigDecimal.class, BigDecimal.class});
        t.setName("tblMovimientosLote");
        try {
            for (Object[] f : Consulta.filas("SELECT fecha, origen, documento, cliente, entrada, salida FROM obtenermovimientoslote(?)", lote)) {
                Ui.modelo(t).addRow(new Object[]{Ui.fechaHora(f[0]), f[1], f[2], f[3], Ui.numero(f[4]), Ui.numero(f[5])});
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
            return null;
        }
        Ui.colorearFilas(t, r -> Ui.modelo(t).getValueAt(r, 4) != null ? Reportes.VERDE : null);
        JDialog d = new JDialog(frmCambiarCaja.ventana(this), "Lote " + m.getValueAt(fila, 4) + " - " + m.getValueAt(fila, 2),
                JDialog.ModalityType.MODELESS);
        d.setName("dlgMovimientosLote");
        JButton cerrar = Ui.boton("Cerrar", null, e -> d.dispose());
        d.getContentPane().add(new JScrollPane(t), BorderLayout.CENTER);
        d.getContentPane().add(Ui.fila(cerrar), BorderLayout.SOUTH);
        d.setSize(760, 360);
        d.setLocationRelativeTo(this);
        d.setVisible(true);
        return d;
    }

    public JTable getTabla() {
        return tabla;
    }
}
