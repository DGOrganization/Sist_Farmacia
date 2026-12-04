package Vista;

import java.awt.BorderLayout;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.text.MessageFormat;
import java.util.LinkedHashSet;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;
import modelo.Consulta;
import modelo.Errores;

/**
 * Procesos > Pedido Sugerido: productos que llegaron al mínimo o que no alcanzan para los próximos
 * días al ritmo de venta reciente, con la cantidad sugerida, el último proveedor y el último costo.
 * La columna "Pedir" se puede cambiar; el pedido se exporta a Excel o se imprime por proveedor.
 */
public class frmPedidoSugerido extends JInternalFrame {

    record Item(Integer id, String nombre) {
        @Override
        public String toString() {
            return nombre;
        }
    }

    static final int PEDIR = 10;

    final JSpinner spDiasVenta = new JSpinner(new SpinnerNumberModel(30, 1, 365, 5));
    final JSpinner spDiasCubrir = new JSpinner(new SpinnerNumberModel(15, 1, 180, 5));
    final JComboBox<Item> cbBodega = new JComboBox<>();
    final JComboBox<String> cbProveedor = new JComboBox<>();
    final JTextField txtBuscar = new JTextField(14);
    final JLabel lblResumen = new JLabel(" ");
    /** Columna 0 (código de inventario) oculta. */
    final JTable tabla = Ui.tabla(
            new String[]{"Id", "Código", "Producto", "Bodega", "Existencia", "Mínimo", "Máximo", "Vendido",
                "Venta diaria", "Sugerido", "Pedir", "Proveedor", "Último costo", "Subtotal"},
            new Class<?>[]{Integer.class, String.class, String.class, String.class, BigDecimal.class, Integer.class,
                Integer.class, BigDecimal.class, BigDecimal.class, BigDecimal.class, BigDecimal.class, String.class,
                BigDecimal.class, BigDecimal.class}, PEDIR);
    private boolean cargando;

    public frmPedidoSugerido() {
        super("Pedido sugerido", true, true, true, true);
        setName("frmPedidoSugerido");
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inventario16.png")));
        spDiasVenta.setName("spDiasVenta");
        spDiasCubrir.setName("spDiasCubrir");
        cbBodega.setName("cbBodega");
        cbProveedor.setName("cbProveedor");
        txtBuscar.setName("txtBuscar");
        tabla.setName("tabla");
        lblResumen.setName("lblResumen");
        spDiasVenta.setToolTipText("Se calcula la venta diaria con las ventas de estos últimos días");
        spDiasCubrir.setToolTipText("El pedido debe alcanzar para estos días");
        txtBuscar.setToolTipText("Código, producto o proveedor");

        cbBodega.addItem(new Item(null, "Todas"));
        try {
            for (Object[] f : Consulta.filas("SELECT id, nombre FROM bodegas WHERE coalesce(estado, true) ORDER BY nombre")) {
                cbBodega.addItem(new Item((Integer) f[0], (String) f[1]));
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }

        javax.swing.JPanel filtros = new javax.swing.JPanel(new java.awt.GridLayout(2, 1));
        filtros.add(Ui.fila(new JLabel("Ritmo de venta de los últimos"), spDiasVenta, new JLabel("días; pedir para"), spDiasCubrir,
                new JLabel("días")));
        filtros.add(Ui.fila(new JLabel("Bodega:"), cbBodega, new JLabel("   Proveedor:"), cbProveedor,
                new JLabel("   Buscar:"), txtBuscar));
        add(filtros, BorderLayout.NORTH);
        add(new JScrollPane(tabla), BorderLayout.CENTER);
        javax.swing.JPanel pie = new javax.swing.JPanel(new BorderLayout());
        lblResumen.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        pie.add(lblResumen, BorderLayout.CENTER);
        pie.add(Ui.fila(
                Ui.boton("Actualizar", "refresh16.png", e -> cargar()),
                Ui.boton("Exportar a Excel", "excel24.png", e -> Excel.exportarTabla(this, tabla, "Pedido", "Pedido_sugerido")),
                Ui.boton("Imprimir", "print24.png", e -> imprimir())), BorderLayout.EAST);
        add(pie, BorderLayout.SOUTH);

        tabla.getColumnModel().removeColumn(tabla.getColumnModel().getColumn(0));
        tabla.getColumnModel().getColumn(1).setPreferredWidth(240);
        tabla.getColumnModel().getColumn(10).setPreferredWidth(170);
        Ui.colorearFilas(tabla, fila -> {
            BigDecimal ex = (BigDecimal) Ui.modelo(tabla).getValueAt(fila, 4);
            return ex != null && ex.signum() <= 0 ? frmAlertas.colorDe("Agotado") : null;
        });
        Ui.modelo(tabla).addTableModelListener(e -> {
            if (!cargando && e.getColumn() == PEDIR) {
                recalcular();
            }
        });
        spDiasVenta.addChangeListener(e -> cargar());
        spDiasCubrir.addChangeListener(e -> cargar());
        cbBodega.addActionListener(e -> cargar());
        cbProveedor.addActionListener(e -> filtrar());
        Ui.filtrarAlEscribir(tabla, txtBuscar, this::filtrar);
        Atajos.tecla(getRootPane(), "F5", this::cargar);
        setSize(1180, 560);
        cargar();
    }

    void cargar() {
        cargando = true;
        DefaultTableModel m = Ui.modelo(tabla);
        m.setRowCount(0);
        Set<String> proveedores = new LinkedHashSet<>();
        try {
            for (Object[] f : Consulta.filas("SELECT * FROM pedidosugerido(?, ?, ?::int)", spDiasVenta.getValue(),
                    spDiasCubrir.getValue(), ((Item) cbBodega.getSelectedItem()).id())) {
                String prov = f[11] == null ? "Sin compras registradas" : (String) f[11];
                proveedores.add(prov);
                BigDecimal sugerido = Ui.numero(f[9]);
                m.addRow(new Object[]{f[0], f[1], f[2], f[3], Ui.numero(f[4]), f[5], f[6], Ui.numero(f[7]),
                    Ui.numero(f[8]) == null ? null : Ui.numero(f[8]).setScale(2, RoundingMode.HALF_UP), sugerido, sugerido,
                    prov, Ui.numero(f[12]), null});
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
        Object antes = cbProveedor.getSelectedItem();
        cbProveedor.removeAllItems();
        cbProveedor.addItem("Todos");
        proveedores.stream().sorted().forEach(cbProveedor::addItem);
        cbProveedor.setSelectedItem(antes != null && proveedores.contains(antes) ? antes : "Todos");
        cargando = false;
        recalcular();
        filtrar();
    }

    /** Subtotal por fila (pedir × último costo) y total del pedido. */
    void recalcular() {
        cargando = true;
        DefaultTableModel m = Ui.modelo(tabla);
        BigDecimal total = BigDecimal.ZERO;
        int productos = 0;
        for (int i = 0; i < m.getRowCount(); i++) {
            BigDecimal pedir = (BigDecimal) m.getValueAt(i, PEDIR);
            BigDecimal costo = (BigDecimal) m.getValueAt(i, 12);
            BigDecimal sub = pedir == null || costo == null ? null : pedir.multiply(costo).setScale(2, RoundingMode.HALF_UP);
            m.setValueAt(sub, i, 13);
            if (pedir != null && pedir.signum() > 0) {
                productos++;
                total = total.add(sub == null ? BigDecimal.ZERO : sub);
            }
        }
        cargando = false;
        lblResumen.setText(m.getRowCount() == 0 ? "No hay productos que pedir con estos criterios"
                : productos + " producto(s) a pedir · costo estimado " + Montos.formato(total)
                + "   (cambie la columna «Pedir» para ajustar)");
    }

    void filtrar() {
        String prov = (String) cbProveedor.getSelectedItem();
        Ui.aplicarFiltro(tabla, txtBuscar.getText(),
                fila -> prov == null || "Todos".equals(prov) || prov.equals(Ui.modelo(tabla).getValueAt(fila, 11)), 1, 2, 11);
    }

    private void imprimir() {
        try {
            String prov = (String) cbProveedor.getSelectedItem();
            tabla.print(JTable.PrintMode.FIT_WIDTH,
                    new MessageFormat("Pedido sugerido" + (prov == null || "Todos".equals(prov) ? "" : " - " + prov)),
                    new MessageFormat("Página {0}"));
        } catch (java.awt.print.PrinterException ex) {
            javax.swing.JOptionPane.showMessageDialog(this, "No se pudo imprimir: " + ex.getMessage(), Ui.titulo(),
                    javax.swing.JOptionPane.ERROR_MESSAGE);
        }
    }

    public JTable getTabla() {
        return tabla;
    }
}
