package Vista;

import configuracion.Gestionar;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionListener;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDesktopPane;
import javax.swing.JInternalFrame;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableModel;
import javax.swing.table.TableRowSorter;

/** Utilidades comunes de las pantallas hechas en código (2026). */
public final class Ui {

    public static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    public static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy hh:mm a");

    private Ui() {
    }

    public static String titulo() {
        String t = new Gestionar().Leer("Empresa", "nombre");
        return t == null ? "Sistema de Farmacia" : t;
    }

    /** Tabla con modelo propio: solo se editan las columnas indicadas; ordena al hacer clic en el encabezado. */
    public static JTable tabla(String[] columnas, Class<?>[] tipos, int... editables) {
        Set<Integer> ed = new java.util.HashSet<>();
        for (int e : editables) {
            ed.add(e);
        }
        DefaultTableModel m = new DefaultTableModel(columnas, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return ed.contains(c);
            }

            @Override
            public Class<?> getColumnClass(int c) {
                return tipos[c];
            }
        };
        JTable t = new JTable(m) {
            @Override
            @SuppressWarnings("unchecked")
            public Component prepareRenderer(javax.swing.table.TableCellRenderer r, int fila, int col) {
                Component c = super.prepareRenderer(r, fila, col);
                if (!isRowSelected(fila) && getClientProperty("colorFila") instanceof java.util.function.Function<?, ?> f) {
                    Color color = ((java.util.function.Function<Integer, Color>) f).apply(convertRowIndexToModel(fila));
                    // Sin color propio se vuelve al fondo normal (el renderizador se reutiliza entre filas).
                    c.setBackground(color != null ? mezclar(color, fondoTabla(), 0.28) : getBackground());
                }
                return c;
            }
        };
        t.setRowHeight(24);
        t.setAutoCreateRowSorter(true);
        t.setFillsViewportHeight(true);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        t.setDefaultRenderer(BigDecimal.class, new Numero());
        t.setDefaultRenderer(LocalDate.class, new Texto(v -> ((LocalDate) v).format(FECHA)));
        t.setDefaultRenderer(LocalDateTime.class, new Texto(v -> ((LocalDateTime) v).format(FECHA_HORA)));
        return t;
    }

    /** Color de fondo de cada fila (según la fila del modelo); null deja el color normal. */
    public static void colorearFilas(JTable t, java.util.function.Function<Integer, Color> color) {
        t.putClientProperty("colorFila", color);
    }

    public static DefaultTableModel modelo(JTable t) {
        return (DefaultTableModel) t.getModel();
    }

    /** Fila del modelo que corresponde a la fila seleccionada (o -1). */
    public static int seleccion(JTable t) {
        int v = t.getSelectedRow();
        return v < 0 ? -1 : t.convertRowIndexToModel(v);
    }

    /** Filtra la tabla mientras se escribe (sin distinguir mayúsculas ni tildes). */
    public static void filtrarAlEscribir(JTable t, JTextField campo, Runnable alCambiar) {
        campo.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { alCambiar.run(); }
            @Override public void removeUpdate(DocumentEvent e) { alCambiar.run(); }
            @Override public void changedUpdate(DocumentEvent e) { alCambiar.run(); }
        });
    }

    /** Filtro de texto (en las columnas dadas, o en todas) más una condición adicional. */
    @SuppressWarnings("unchecked")
    public static void aplicarFiltro(JTable t, String texto, java.util.function.Predicate<Integer> extra, int... columnas) {
        String buscado = normalizar(texto);
        RowFilter<TableModel, Integer> f = new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends TableModel, ? extends Integer> e) {
                if (extra != null && !extra.test(e.getIdentifier())) {
                    return false;
                }
                if (buscado.isEmpty()) {
                    return true;
                }
                int n = e.getValueCount();
                for (int c = 0; c < n; c++) {
                    final int col = c;
                    if (columnas.length > 0 && java.util.Arrays.stream(columnas).noneMatch(x -> x == col)) {
                        continue;
                    }
                    Object v = e.getValue(c);
                    if (v != null && normalizar(v.toString()).contains(buscado)) {
                        return true;
                    }
                }
                return false;
            }

        };
        if (!(t.getRowSorter() instanceof TableRowSorter)) {
            t.setRowSorter(new TableRowSorter<>(t.getModel()));
        }
        ((TableRowSorter<TableModel>) t.getRowSorter()).setRowFilter(f);
    }

    public static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().trim();
    }

    public static JButton boton(String texto, String icono, ActionListener accion) {
        JButton b = new JButton(texto);
        if (icono != null) {
            java.net.URL url = Ui.class.getResource("/Iconos/" + icono);
            if (url != null) {
                b.setIcon(new ImageIcon(url));
            }
        }
        b.addActionListener(accion);
        return b;
    }

    public static JPanel fila(Component... componentes) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        for (Component c : componentes) {
            p.add(c);
        }
        return p;
    }

    /** Agrega la ventana al escritorio, la muestra maximizada y la selecciona. */
    public static void abrir(JDesktopPane escritorio, JInternalFrame f) {
        escritorio.add(f);
        f.pack();
        f.setVisible(true);
        try {
            f.setMaximum(true);
            f.setSelected(true);
        } catch (java.beans.PropertyVetoException ex) {
            // se queda con su tamaño
        }
    }

    public static BigDecimal numero(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof BigDecimal b) {
            return b;
        }
        if (v instanceof Number n) {
            return new BigDecimal(n.toString());
        }
        String s = v.toString().trim().replace("$", "").replace(",", "");
        if (s.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(s);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public static LocalDate fecha(Object v) {
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        return v instanceof LocalDate d ? d : null;
    }

    public static LocalDateTime fechaHora(Object v) {
        if (v instanceof java.sql.Timestamp t) {
            return t.toLocalDateTime();
        }
        return v instanceof LocalDateTime d ? d : null;
    }

    /** Colores suaves para resaltar filas que funcionan con tema claro y oscuro. */
    public static Color mezclar(Color base, Color fondo, double peso) {
        return new Color((int) (base.getRed() * peso + fondo.getRed() * (1 - peso)),
                (int) (base.getGreen() * peso + fondo.getGreen() * (1 - peso)),
                (int) (base.getBlue() * peso + fondo.getBlue() * (1 - peso)));
    }

    public static Color fondoTabla() {
        Color c = UIManager.getColor("Table.background");
        return c == null ? Color.WHITE : c;
    }

    public static List<Object[]> filasDe(JTable t) {
        List<Object[]> l = new ArrayList<>();
        DefaultTableModel m = modelo(t);
        for (int r = 0; r < m.getRowCount(); r++) {
            Object[] f = new Object[m.getColumnCount()];
            for (int c = 0; c < f.length; c++) {
                f[c] = m.getValueAt(r, c);
            }
            l.add(f);
        }
        return l;
    }

    /** Números con dos decimales alineados a la derecha. */
    public static class Numero extends DefaultTableCellRenderer {
        public Numero() {
            setHorizontalAlignment(SwingConstants.RIGHT);
        }

        @Override
        protected void setValue(Object v) {
            setText(v instanceof BigDecimal b ? b.setScale(2, RoundingMode.HALF_UP).toPlainString() : v == null ? "" : v.toString());
        }
    }

    public static class Texto extends DefaultTableCellRenderer {
        private final java.util.function.Function<Object, String> formato;

        public Texto(java.util.function.Function<Object, String> formato) {
            this.formato = formato;
        }

        @Override
        protected void setValue(Object v) {
            setText(v == null ? "" : formato.apply(v));
        }
    }

    public static void cuandoSeleccione(JTable t, Consumer<Integer> accion) {
        t.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                accion.accept(seleccion(t));
            }
        });
    }
}
