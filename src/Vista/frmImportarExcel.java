package Vista;

import java.awt.BorderLayout;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import modelo.Errores;
import modelo.Precio_modelo;
import org.json.JSONArray;

/**
 * Procesos > Importar desde Excel: crea o actualiza productos, precios y (si se marca)
 * existencias desde un .xlsx con el formato de la exportación. Primero se revisa el archivo
 * (nada se guarda) y solo se importa si ninguna fila tiene error.
 */
public class frmImportarExcel extends JInternalFrame {

    final JTextField txtArchivo = new JTextField(40);
    final JCheckBox chkExistencias = new JCheckBox("Actualizar también las existencias de los productos que ya existen");
    final JLabel lblResumen = new JLabel(" ");
    final JButton btnImportar = Ui.boton("Importar", "import_data24.png", e -> procesar(true));
    final JTable tabla = Ui.tabla(new String[]{"Fila", "Código", "Producto", "Acción", "Detalle"},
            new Class<?>[]{Integer.class, String.class, String.class, String.class, String.class});
    private JSONArray filas;

    public frmImportarExcel() {
        super("Importar inventario desde Excel", true, true, true, true);
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/import_data16.png")));
        txtArchivo.setName("txtArchivo");
        chkExistencias.setName("chkExistencias");
        btnImportar.setName("btnImportar");
        tabla.setName("tabla");
        lblResumen.setName("lblResumen");
        txtArchivo.setEditable(false);
        chkExistencias.setToolTipText("Si no se marca, la columna Existencia solo se usa para los productos nuevos: así un archivo "
                + "exportado hace días no devuelve las existencias a como estaban (las ventas posteriores se perderían).");

        JPanel arriba = new JPanel(new BorderLayout());
        arriba.add(Ui.fila(new JLabel("Archivo:"), txtArchivo,
                Ui.boton("Elegir…", "open24.png", e -> elegir()),
                Ui.boton("Descargar plantilla", "excel24.png", e -> ExcelInventario.exportar(this))), BorderLayout.NORTH);
        arriba.add(Ui.fila(chkExistencias), BorderLayout.CENTER);
        arriba.add(new JLabel("<html><div style='padding:2px 8px'>Columnas: Código, Producto, Descripción, Categoría, Bodega, "
                + "Unidad, Existencia, Mínimo, Máximo, Vencimiento, Precio 1, Precio 2, … · Un producto se identifica por "
                + "su código y bodega (sin código, por su nombre y bodega): si existe se actualiza, si no se crea (necesita producto, categoría, unidad y un precio). "
                + "Las celdas vacías no cambian nada. Categorías, unidades y bodegas deben existir con el mismo nombre.</div></html>"),
                BorderLayout.SOUTH);
        add(arriba, BorderLayout.NORTH);
        add(new JScrollPane(tabla), BorderLayout.CENTER);
        JPanel abajo = new JPanel(new BorderLayout());
        abajo.add(lblResumen, BorderLayout.WEST);
        abajo.add(Ui.fila(Ui.boton("Revisar", "preview24.png", e -> procesar(false)), btnImportar), BorderLayout.EAST);
        add(abajo, BorderLayout.SOUTH);
        btnImportar.setEnabled(false);
        tabla.getColumnModel().getColumn(2).setPreferredWidth(220);
        tabla.getColumnModel().getColumn(4).setPreferredWidth(420);
        Ui.colorearFilas(tabla, f -> switch (String.valueOf(Ui.modelo(tabla).getValueAt(f, 3))) {
            case "Error" -> new Color(0xE5, 0x39, 0x35);
            case "Nuevo" -> new Color(0x43, 0xA0, 0x47);
            case "Actualizar" -> new Color(0x1E, 0x88, 0xE5);
            default -> null;
        });
        chkExistencias.addActionListener(e -> {
            if (filas != null) {
                cargarArchivo(Path.of(txtArchivo.getText()));
            }
        });
        setSize(1050, 600);
    }

    void elegir() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Elegir archivo de Excel");
        fc.setFileFilter(new FileNameExtensionFilter("Libro de Excel (*.xlsx)", "xlsx"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            cargarArchivo(fc.getSelectedFile().toPath());
        }
    }

    /** Lee el archivo y lo revisa contra la base de datos (sin guardar). */
    public void cargarArchivo(Path archivo) {
        txtArchivo.setText(archivo.toString());
        try {
            filas = ExcelInventario.leer(archivo, chkExistencias.isSelected());
        } catch (IOException | RuntimeException ex) {
            filas = null;
            Ui.modelo(tabla).setRowCount(0);
            btnImportar.setEnabled(false);
            lblResumen.setText("  ");
            JOptionPane.showMessageDialog(this, "No se pudo leer el archivo:\n" + ex.getMessage(), Ui.titulo(), JOptionPane.ERROR_MESSAGE);
            return;
        }
        procesar(false);
    }

    void procesar(boolean aplicar) {
        if (filas == null) {
            JOptionPane.showMessageDialog(this, "Elija primero el archivo de Excel", Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (filas.isEmpty()) {
            JOptionPane.showMessageDialog(this, "El archivo no tiene productos debajo de los encabezados", Ui.titulo(),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (aplicar && JOptionPane.showConfirmDialog(this, "¿Importar los cambios revisados?", Ui.titulo(),
                JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        try {
            List<Object[]> r = Precio_modelo.Importar(frmMenu.usuarioActual.getEmpleado().getId(), filas, aplicar);
            DefaultTableModel m = Ui.modelo(tabla);
            m.setRowCount(0);
            int nuevos = 0, actualizados = 0, iguales = 0, errores = 0;
            for (Object[] f : r) {
                m.addRow(f);
                switch (String.valueOf(f[3])) {
                    case "Nuevo" -> nuevos++;
                    case "Actualizar" -> actualizados++;
                    case "Error" -> errores++;
                    default -> iguales++;
                }
            }
            String resumen = nuevos + " nuevos · " + actualizados + " por actualizar · " + iguales + " sin cambios · "
                    + errores + " con error";
            if (aplicar && errores == 0) {
                lblResumen.setText("  Importado: " + resumen.replace("por actualizar", "actualizados"));
                btnImportar.setEnabled(false);
                filas = null;
                JOptionPane.showMessageDialog(this, "Importación terminada:\n" + nuevos + " productos nuevos y "
                        + actualizados + " actualizados", Ui.titulo(), JOptionPane.INFORMATION_MESSAGE);
            } else {
                lblResumen.setText("  Revisión: " + resumen + (errores > 0 ? " — corrija el archivo y vuelva a elegirlo" : ""));
                btnImportar.setEnabled(errores == 0 && nuevos + actualizados > 0);
            }
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
        }
    }
}
