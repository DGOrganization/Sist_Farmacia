package Vista;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import modelo.Alerta_modelo;
import modelo.Errores;

/**
 * Consultas > Alertas de Inventario: productos vencidos, agotados, por vencer y bajo la
 * existencia mínima, con colores por tipo de alerta y exportación a Excel.
 */
public class frmAlertas extends JInternalFrame {

    static final String[] TIPOS = {"Todas", "Vencido", "Agotado", "Por vencer", "Bajo mínimo"};

    final JSpinner spDias = new JSpinner(new SpinnerNumberModel(Alerta_modelo.diasAviso(), 0, 730, 5));
    final JComboBox<String> cbTipo = new JComboBox<>(TIPOS);
    final JTextField txtBuscar = new JTextField(18);
    final JLabel lblResumen = new JLabel(" ");
    final JTable tabla = Ui.tabla(
            new String[]{"Alerta", "Código", "Producto", "Bodega", "Existencia", "Mínimo", "Vence", "Días"},
            new Class<?>[]{String.class, String.class, String.class, String.class, BigDecimal.class, Integer.class,
                java.time.LocalDate.class, Integer.class});

    public frmAlertas() {
        super("Alertas de inventario", true, true, true, true);
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inventario16.png")));
        spDias.setName("spDias");
        cbTipo.setName("cbTipo");
        txtBuscar.setName("txtBuscar");
        tabla.setName("tabla");
        txtBuscar.setToolTipText("Código, producto o bodega");
        spDias.setToolTipText("Avisar de los productos que vencen dentro de estos días");

        add(Ui.fila(new JLabel("Avisar vencimientos con"), spDias, new JLabel("días de anticipación"),
                new JLabel("   Mostrar:"), cbTipo, new JLabel("   Buscar:"), txtBuscar,
                Ui.boton("Actualizar", "refresh16.png", e -> cargar()),
                Ui.boton("Exportar a Excel", "excel24.png", e -> Excel.exportarTabla(this, tabla, "Alertas", "Alertas_inventario"))),
                BorderLayout.NORTH);
        add(new JScrollPane(tabla), BorderLayout.CENTER);
        lblResumen.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        lblResumen.setName("lblResumen");
        add(lblResumen, BorderLayout.SOUTH);

        Ui.colorearFilas(tabla, fila -> colorDe((String) Ui.modelo(tabla).getValueAt(fila, 0)));
        tabla.getColumnModel().getColumn(0).setCellRenderer(new Negrita());
        tabla.getColumnModel().getColumn(2).setPreferredWidth(260);
        spDias.addChangeListener(e -> {
            Alerta_modelo.setDiasAviso((Integer) spDias.getValue());
            cargar();
        });
        cbTipo.addActionListener(e -> filtrar());
        Ui.filtrarAlEscribir(tabla, txtBuscar, this::filtrar);
        setSize(1000, 560);
        cargar();
    }

    void cargar() {
        DefaultTableModel m = Ui.modelo(tabla);
        m.setRowCount(0);
        Map<String, Integer> conteo = new LinkedHashMap<>();
        for (int i = 1; i < TIPOS.length; i++) {
            conteo.put(TIPOS[i], 0);
        }
        try {
            for (Object[] f : Alerta_modelo.Listar((Integer) spDias.getValue())) {
                m.addRow(new Object[]{f[8], f[1], f[2], f[3], f[4], f[5], Ui.fecha(f[6]), f[7]});
                conteo.merge((String) f[8], 1, Integer::sum);
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
        StringBuilder sb = new StringBuilder();
        conteo.forEach((k, v) -> sb.append(sb.length() == 0 ? "" : "   ·   ").append(k).append(": ").append(v));
        lblResumen.setText(sb.toString());
        filtrar();
    }

    void filtrar() {
        String tipo = (String) cbTipo.getSelectedItem();
        Ui.aplicarFiltro(tabla, txtBuscar.getText(),
                fila -> "Todas".equals(tipo) || tipo.equals(Ui.modelo(tabla).getValueAt(fila, 0)), 1, 2, 3);
    }

    /** Cantidad de alertas (para el aviso del menú principal). */
    public static int contar() {
        try {
            List<Object[]> l = Alerta_modelo.Listar(Alerta_modelo.diasAviso());
            return l.size();
        } catch (SQLException ex) {
            return 0;
        }
    }

    static Color colorDe(String alerta) {
        if (alerta == null) {
            return null;
        }
        return switch (alerta) {
            case "Vencido" -> new Color(0xE5, 0x39, 0x35);
            case "Agotado" -> new Color(0x75, 0x75, 0x75);
            case "Por vencer" -> new Color(0xF9, 0xA8, 0x25);
            case "Bajo mínimo" -> new Color(0xFB, 0x8C, 0x00);
            default -> null;
        };
    }

    private static class Negrita extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foco, int r, int c) {
            Component comp = super.getTableCellRendererComponent(t, v, sel, foco, r, c);
            comp.setFont(comp.getFont().deriveFont(java.awt.Font.BOLD));
            return comp;
        }
    }
}
