package Vista;

import com.toedter.calendar.JDateChooser;
import impresion.DocumentoReporte;
import impresion.VistaPrevia;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.sql.SQLException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import modelo.Consulta;
import modelo.Errores;

/**
 * Pantalla común de los reportes: filtros (período, bodega, categoría, producto), tabla con
 * búsqueda, totales al pie, vista previa / impresión en hoja carta y exportación a Excel.
 */
public class frmReporte extends JInternalFrame {

    /** Opción de un combo de filtro (id null = todos). */
    public record Opcion(Integer id, String nombre) {
        @Override
        public String toString() {
            return nombre;
        }
    }

    private static final DecimalFormat DINERO = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));

    private final JComboBox<Reportes.Vista> cbVista;
    private final JDateChooser dcDesde = new JDateChooser();
    private final JDateChooser dcHasta = new JDateChooser();
    private final JComboBox<Opcion> cbBodega = new JComboBox<>();
    private final JComboBox<Opcion> cbCategoria = new JComboBox<>();
    private final JComboBox<Opcion> cbProducto = new JComboBox<>();
    private final JTextField txtBuscar = new JTextField(16);
    private final JLabel lblTotales = new JLabel(" ");
    private final JPanel panelTabla = new JPanel(new BorderLayout());
    private final JPanel filtros = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
    private final JLabel lDesde = new JLabel("Desde:"), lHasta = new JLabel("Hasta:"), lBodega = new JLabel("Bodega:"),
            lCategoria = new JLabel("Categoría:"), lProducto = new JLabel("Producto:");
    private JTable tabla;
    private Reportes.Vista vista;
    private boolean generado;

    public frmReporte(String titulo, Reportes.Vista... vistas) {
        super(titulo, true, true, true, true);
        setName("frmReporte");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        cbVista = new JComboBox<>(vistas);
        cbVista.setName("cbVista");
        dcDesde.setName("dcDesde");
        dcHasta.setName("dcHasta");
        cbBodega.setName("cbBodega");
        cbCategoria.setName("cbCategoria");
        cbProducto.setName("cbProducto");
        txtBuscar.setName("txtBuscar");
        lblTotales.setName("lblTotales");
        lblTotales.setFont(lblTotales.getFont().deriveFont(Font.BOLD));
        for (JDateChooser dc : new JDateChooser[]{dcDesde, dcHasta}) {
            dc.setDateFormatString("dd/MM/yyyy");
            dc.setPreferredSize(new java.awt.Dimension(130, 26));
        }
        setDesde(LocalDate.now().withDayOfMonth(1));
        setHasta(LocalDate.now());
        cargarCombos();

        if (vistas.length > 1) {
            filtros.add(new JLabel("Ver:"));
            filtros.add(cbVista);
        }
        filtros.add(lDesde);
        filtros.add(dcDesde);
        filtros.add(lHasta);
        filtros.add(dcHasta);
        filtros.add(lBodega);
        filtros.add(cbBodega);
        filtros.add(lCategoria);
        filtros.add(cbCategoria);
        filtros.add(lProducto);
        filtros.add(cbProducto);
        JButton generar = Ui.boton("Generar", "refresh24.png", e -> generar());
        generar.setName("btnGenerar");
        filtros.add(generar);
        filtros.add(new JLabel("  Buscar:"));
        filtros.add(txtBuscar);

        JButton previa = Ui.boton("Vista previa / Imprimir", "preview24.png", e -> vistaPrevia());
        previa.setName("btnVistaPrevia");
        JButton excel = Ui.boton("Exportar a Excel", "excel24.png", e -> exportar());
        excel.setName("btnExcel");
        JButton cerrar = Ui.boton("Cerrar", null, e -> dispose());
        cerrar.setName("btnCerrar");
        JPanel pie = new JPanel(new BorderLayout());
        pie.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        pie.add(lblTotales, BorderLayout.CENTER);
        pie.add(Ui.fila(previa, excel, cerrar), BorderLayout.EAST);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(filtros, BorderLayout.NORTH);
        getContentPane().add(panelTabla, BorderLayout.CENTER);
        getContentPane().add(pie, BorderLayout.SOUTH);

        cbVista.addActionListener(e -> cambiarVista((Reportes.Vista) cbVista.getSelectedItem(), true));
        cambiarVista(vistas[0], false);
        generar();
        setSize(1100, 600);
    }

    private void cargarCombos() {
        try {
            cbBodega.addItem(new Opcion(null, "Todas"));
            for (Object[] f : Consulta.filas("SELECT id, nombre FROM bodegas WHERE coalesce(estado, true) ORDER BY nombre")) {
                cbBodega.addItem(new Opcion(((Number) f[0]).intValue(), (String) f[1]));
            }
            cbCategoria.addItem(new Opcion(null, "Todas"));
            for (Object[] f : Consulta.filas("SELECT id, nombre FROM categorias WHERE coalesce(estado, true) ORDER BY nombre")) {
                cbCategoria.addItem(new Opcion(((Number) f[0]).intValue(), (String) f[1]));
            }
            cbProducto.addItem(new Opcion(null, "Todos los productos"));
            for (Object[] f : Consulta.filas("SELECT i.id, concat_ws(' - ', nullif(btrim(i.internalcod), ''), a.nombre)"
                    + " || coalesce(' (' || b.nombre || ')', '') FROM inventario i JOIN articulos a ON a.id = i.idarticulo"
                    + " LEFT JOIN bodegas b ON b.id = i.idbodega ORDER BY a.nombre, b.nombre, i.id")) {
                cbProducto.addItem(new Opcion(((Number) f[0]).intValue(), (String) f[1]));
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
        cbProducto.setMaximumRowCount(20);
    }

    private void cambiarVista(Reportes.Vista v, boolean regenerar) {
        vista = v;
        lDesde.setVisible(v.periodo());
        dcDesde.setVisible(v.periodo());
        lHasta.setVisible(v.periodo());
        dcHasta.setVisible(v.periodo());
        lBodega.setVisible(v.bodega());
        cbBodega.setVisible(v.bodega());
        lCategoria.setVisible(v.categoria());
        cbCategoria.setVisible(v.categoria());
        lProducto.setVisible(v.producto());
        cbProducto.setVisible(v.producto());

        tabla = Ui.tabla(v.nombres(), v.tipos());
        tabla.setName("tblReporte");
        tabla.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        if (v.color() != null || v.anulada() >= 0) {
            Ui.colorearFilas(tabla, fila -> {
                Object[] valores = valores(fila);
                if (v.anulada() >= 0 && "Anulada".equals(valores[v.anulada()])) {
                    return Reportes.ROJO;
                }
                return v.color() == null ? null : v.color().apply(valores);
            });
        }
        if (txtBuscar.getClientProperty("filtro") == null) {
            txtBuscar.putClientProperty("filtro", true);
            Ui.filtrarAlEscribir(null, txtBuscar, () -> {
                Ui.aplicarFiltro(tabla, txtBuscar.getText(), null);
                calcularTotales();
            });
        }
        panelTabla.removeAll();
        panelTabla.add(new JScrollPane(tabla), BorderLayout.CENTER);
        panelTabla.revalidate();
        panelTabla.repaint();
        generado = false;
        lblTotales.setText(" ");
        if (regenerar) {
            generar();
        }
    }

    private Object[] valores(int filaModelo) {
        Object[] f = new Object[tabla.getModel().getColumnCount()];
        for (int c = 0; c < f.length; c++) {
            f[c] = tabla.getModel().getValueAt(filaModelo, c);
        }
        return f;
    }

    public Reportes.Filtros filtros() {
        return new Reportes.Filtros(getDesde(), getHasta(), ((Opcion) cbBodega.getSelectedItem()).id(),
                ((Opcion) cbCategoria.getSelectedItem()).id(), ((Opcion) cbProducto.getSelectedItem()).id());
    }

    /** Consulta la base de datos con los filtros elegidos y llena la tabla. */
    public void generar() {
        Reportes.Filtros f = filtros();
        if (vista.periodo()) {
            if (f.desde() == null || f.hasta() == null) {
                JOptionPane.showMessageDialog(this, "Elija las fechas del período", getTitle(), JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (f.desde().isAfter(f.hasta())) {
                JOptionPane.showMessageDialog(this, "La fecha inicial es posterior a la final", getTitle(),
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
        }
        List<Object[]> datos;
        try {
            datos = Consulta.filas(vista.sql(), vista.parametros().apply(f));
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
            return;
        }
        var modelo = Ui.modelo(tabla);
        modelo.setRowCount(0);
        Class<?>[] tipos = vista.tipos();
        for (Object[] d : datos) {
            Object[] fila = new Object[tipos.length];
            for (int c = 0; c < tipos.length; c++) {
                fila[c] = convertir(d[c], tipos[c]);
            }
            modelo.addRow(fila);
        }
        generado = true;
        Ui.aplicarFiltro(tabla, txtBuscar.getText(), null);
        calcularTotales();
    }

    private static Object convertir(Object v, Class<?> tipo) {
        if (v == null) {
            return null;
        }
        if (tipo == LocalDateTime.class) {
            return Ui.fechaHora(v);
        }
        if (tipo == LocalDate.class) {
            return Ui.fecha(v);
        }
        if (tipo == BigDecimal.class) {
            return Ui.numero(v);
        }
        if (tipo == Integer.class && v instanceof Number n) {
            return n.intValue();
        }
        return v.toString();
    }

    /** Totales de las filas visibles (las anuladas no suman). */
    private Object[] totales() {
        List<Reportes.Columna> cols = vista.columnas();
        Object[] tot = new Object[cols.size()];
        for (int c = 0; c < cols.size(); c++) {
            if (cols.get(c).sumar()) {
                tot[c] = cols.get(c).tipo() == Integer.class ? (Object) 0 : BigDecimal.ZERO;
            }
        }
        for (int r = 0; r < tabla.getRowCount(); r++) {
            int m = tabla.convertRowIndexToModel(r);
            if (vista.anulada() >= 0 && "Anulada".equals(tabla.getModel().getValueAt(m, vista.anulada()))) {
                continue;
            }
            for (int c = 0; c < cols.size(); c++) {
                Object v = tabla.getModel().getValueAt(m, c);
                if (tot[c] instanceof BigDecimal b && v instanceof BigDecimal x) {
                    tot[c] = b.add(x);
                } else if (tot[c] instanceof Integer i && v instanceof Integer x) {
                    tot[c] = i + x;
                }
            }
        }
        return tot;
    }

    private void calcularTotales() {
        if (!generado) {
            return;
        }
        StringBuilder sb = new StringBuilder(tabla.getRowCount() + (tabla.getRowCount() == 1 ? " fila" : " filas"));
        Object[] tot = totales();
        for (int c = 0; c < tot.length; c++) {
            if (tot[c] != null) {
                sb.append("   ·   ").append(vista.columnas().get(c).nombre()).append(": ").append(texto(tot[c]));
            }
        }
        long anuladas = 0;
        if (vista.anulada() >= 0) {
            for (int r = 0; r < tabla.getRowCount(); r++) {
                if ("Anulada".equals(tabla.getValueAt(r, vista.anulada()))) {
                    anuladas++;
                }
            }
            if (anuladas > 0) {
                sb.append("   ·   ").append(anuladas).append(anuladas == 1 ? " anulada (no suma)" : " anuladas (no suman)");
            }
        }
        lblTotales.setText(sb.toString());
    }

    static String texto(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof BigDecimal b) {
            return DINERO.format(b.setScale(2, RoundingMode.HALF_UP));
        }
        if (v instanceof LocalDateTime d) {
            return d.format(Ui.FECHA_HORA);
        }
        if (v instanceof LocalDate d) {
            return d.format(Ui.FECHA);
        }
        return v.toString();
    }

    /** Subtítulo del reporte impreso: período y filtros aplicados. */
    private String subtitulo() {
        List<String> partes = new ArrayList<>();
        Reportes.Filtros f = filtros();
        if (vista.periodo()) {
            partes.add("Del " + f.desde().format(Ui.FECHA) + " al " + f.hasta().format(Ui.FECHA));
        }
        if (vista.producto()) {
            partes.add(cbProducto.getSelectedItem().toString());
        }
        List<String> otros = new ArrayList<>();
        if (vista.bodega()) {
            otros.add("Bodega: " + cbBodega.getSelectedItem());
        }
        if (vista.categoria()) {
            otros.add("Categoría: " + cbCategoria.getSelectedItem());
        }
        if (!txtBuscar.getText().isBlank()) {
            otros.add("Búsqueda: " + txtBuscar.getText().trim());
        }
        if (!otros.isEmpty()) {
            partes.add(String.join("   ", otros));
        }
        return String.join("\n", partes);
    }

    /** Documento imprimible con las filas visibles (en el orden y filtro de la tabla). */
    public DocumentoReporte documento() {
        List<Reportes.Columna> cols = vista.columnas();
        boolean[] derecha = new boolean[cols.size()];
        for (int c = 0; c < derecha.length; c++) {
            derecha[c] = cols.get(c).tipo() == BigDecimal.class || cols.get(c).tipo() == Integer.class;
        }
        String titulo = vista.titulo();
        DocumentoReporte doc = new DocumentoReporte(titulo, subtitulo(), vista.nombres(), derecha, vista.horizontal());
        for (int r = 0; r < tabla.getRowCount(); r++) {
            String[] fila = new String[cols.size()];
            for (int c = 0; c < fila.length; c++) {
                fila[c] = texto(tabla.getValueAt(r, c));
            }
            doc.fila(fila);
        }
        Object[] tot = totales();
        boolean hayTotales = false;
        String[] filaTot = new String[cols.size()];
        for (int c = 0; c < tot.length; c++) {
            filaTot[c] = texto(tot[c]);
            hayTotales |= tot[c] != null;
        }
        if (hayTotales) {
            filaTot[0] = "Totales (" + tabla.getRowCount() + ")";
            doc.total(filaTot);
        }
        String resumen = lblTotales.getText();
        if (resumen.contains("anulad")) {
            doc.nota("Las filas anuladas se muestran pero no suman en los totales.");
        }
        return doc;
    }

    private void vistaPrevia() {
        if (!generado) {
            generar();
        }
        VistaPrevia.mostrar(this, documento());
    }

    /** Exporta las filas visibles y la fila de totales. */
    private void exportar() {
        if (!generado) {
            generar();
        }
        Path destino = Excel.elegirDestino(this, vista.titulo().replace(' ', '_'));
        if (destino == null) {
            return;
        }
        try {
            exportar(destino);
            JOptionPane.showMessageDialog(this, "Se exportaron " + tabla.getRowCount() + " filas a\n" + destino,
                    getTitle(), JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "No se pudo guardar el archivo:\n" + ex.getMessage(), getTitle(),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    public void exportar(Path destino) throws IOException {
        List<Object[]> filas = new ArrayList<>();
        for (int r = 0; r < tabla.getRowCount(); r++) {
            Object[] f = new Object[tabla.getColumnCount()];
            for (int c = 0; c < f.length; c++) {
                f[c] = tabla.getValueAt(r, c);
            }
            filas.add(f);
        }
        Object[] tot = totales();
        if (java.util.Arrays.stream(tot).anyMatch(java.util.Objects::nonNull)) {
            tot[0] = "Totales";
            filas.add(tot);
        }
        Excel.escribir(destino, vista.titulo(), List.of(vista.nombres()), filas);
    }

    // ---- Acceso a los filtros (también lo usan las pruebas y otras pantallas) ----

    public LocalDate getDesde() {
        return aLocal(dcDesde.getDate());
    }

    public LocalDate getHasta() {
        return aLocal(dcHasta.getDate());
    }

    public void setDesde(LocalDate d) {
        dcDesde.setDate(aDate(d));
    }

    public void setHasta(LocalDate d) {
        dcHasta.setDate(aDate(d));
    }

    /** Elige el producto (kárdex) y vuelve a generar. */
    public void seleccionarProducto(int codinv) {
        for (int i = 0; i < cbProducto.getItemCount(); i++) {
            Integer id = cbProducto.getItemAt(i).id();
            if (id != null && id == codinv) {
                cbProducto.setSelectedIndex(i);
                generar();
                return;
            }
        }
    }

    public JTable getTabla() {
        return tabla;
    }

    private static LocalDate aLocal(Date d) {
        return d == null ? null : d.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private static Date aDate(LocalDate d) {
        return d == null ? null : Date.from(d.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
