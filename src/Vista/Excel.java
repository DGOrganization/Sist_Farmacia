package Vista;

import java.awt.Component;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.filechooser.FileNameExtensionFilter;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.ReadingOptions;
import org.dhatim.fastexcel.reader.Row;

/** Lectura y escritura de archivos Excel (.xlsx) con FastExcel. */
public final class Excel {

    private Excel() {
    }

    /** Escribe una hoja: encabezados en negrita y una fila por elemento; fechas y números con formato. */
    public static void escribir(Path archivo, String hoja, List<String> encabezados, List<Object[]> filas)
            throws IOException {
        try (OutputStream out = Files.newOutputStream(archivo)) {
            Workbook wb = new Workbook(out, "SistFarmacia", "2.0");
            Worksheet ws = wb.newWorksheet(hoja.length() > 31 ? hoja.substring(0, 31) : hoja);
            int[] ancho = new int[encabezados.size()];
            for (int c = 0; c < encabezados.size(); c++) {
                ws.value(0, c, encabezados.get(c));
                ws.style(0, c).bold().fillColor("DDEBF7").set();
                ancho[c] = encabezados.get(c).length();
            }
            for (int r = 0; r < filas.size(); r++) {
                Object[] fila = filas.get(r);
                for (int c = 0; c < fila.length && c < ancho.length; c++) {
                    Object v = fila[c];
                    if (v == null) {
                        continue;
                    }
                    if (v instanceof java.sql.Date d) {
                        v = d.toLocalDate();
                    } else if (v instanceof java.sql.Timestamp t) {
                        v = t.toLocalDateTime();
                    }
                    if (v instanceof LocalDate d) {
                        ws.value(r + 1, c, d);
                        ws.style(r + 1, c).format("dd/mm/yyyy").set();
                        ancho[c] = Math.max(ancho[c], 10);
                    } else if (v instanceof LocalDateTime d) {
                        ws.value(r + 1, c, d);
                        ws.style(r + 1, c).format("dd/mm/yyyy hh:mm").set();
                        ancho[c] = Math.max(ancho[c], 16);
                    } else if (v instanceof Number n) {
                        ws.value(r + 1, c, n);
                        ancho[c] = Math.max(ancho[c], n.toString().length());
                    } else if (v instanceof Boolean b) {
                        ws.value(r + 1, c, b ? "Sí" : "No");
                    } else {
                        String s = v.toString();
                        ws.value(r + 1, c, s);
                        ancho[c] = Math.max(ancho[c], Math.min(s.length(), 60));
                    }
                }
            }
            for (int c = 0; c < ancho.length; c++) {
                ws.width(c, ancho[c] + 3);
            }
            ws.freezePane(0, 1);
            wb.finish();
        }
    }

    /** Lee la primera hoja: cada fila como lista de valores (String, BigDecimal, LocalDate o null). */
    public static List<List<Object>> leer(Path archivo) throws IOException {
        List<List<Object>> filas = new ArrayList<>();
        try (ReadableWorkbook wb = new ReadableWorkbook(archivo.toFile(), new ReadingOptions(true, false));
             Stream<Row> rows = wb.getFirstSheet().openStream()) {
            rows.forEach(row -> {
                List<Object> valores = new ArrayList<>();
                for (int c = 0; c < row.getCellCount(); c++) {
                    valores.add(valor(row.getCell(c)));
                }
                while (filas.size() < row.getRowNum() - 1) {
                    filas.add(new ArrayList<>()); // filas vacías intermedias
                }
                filas.add(valores);
            });
        }
        return filas;
    }

    private static Object valor(Cell cell) {
        if (cell == null || cell.getType() == CellType.EMPTY) {
            return null;
        }
        switch (cell.getType()) {
            case NUMBER:
                String formato = cell.getDataFormatString();
                Integer id = cell.getDataFormatId();
                boolean fecha = (id != null && ((id >= 14 && id <= 22) || (id >= 45 && id <= 47)))
                        || (formato != null && formato.toLowerCase().matches(".*(d|yy).*") && !formato.contains("0"));
                if (fecha) {
                    return cell.asDate().toLocalDate();
                }
                return cell.asNumber();
            case BOOLEAN:
                return cell.asBoolean() ? "Sí" : "No";
            case FORMULA:
                String raw = cell.getRawValue();
                try {
                    return raw == null ? null : new BigDecimal(raw);
                } catch (NumberFormatException ex) {
                    return raw;
                }
            default:
                String s = cell.getText();
                return s == null || s.isBlank() ? null : s.trim();
        }
    }

    /** Pregunta dónde guardar un .xlsx (sugiere la carpeta Documentos). Devuelve null si se cancela. */
    public static Path elegirDestino(Component padre, String nombreSugerido) {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Guardar como Excel");
        fc.setFileFilter(new FileNameExtensionFilter("Libro de Excel (*.xlsx)", "xlsx"));
        fc.setSelectedFile(new File(fc.getCurrentDirectory(), nombreSugerido + "_"
                + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) + ".xlsx"));
        if (fc.showSaveDialog(padre) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File f = fc.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".xlsx")) {
            f = new File(f.getParentFile(), f.getName() + ".xlsx");
        }
        if (f.exists() && JOptionPane.showConfirmDialog(padre, "El archivo " + f.getName() + " ya existe. ¿Reemplazarlo?",
                "Exportar a Excel", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return null;
        }
        return f.toPath();
    }

    /** Exporta las filas visibles de una tabla (con su orden y filtro) a un .xlsx elegido por el usuario. */
    public static void exportarTabla(Component padre, JTable tabla, String hoja, String nombreSugerido) {
        Path destino = elegirDestino(padre, nombreSugerido);
        if (destino == null) {
            return;
        }
        List<String> enc = new ArrayList<>();
        for (int c = 0; c < tabla.getColumnCount(); c++) {
            enc.add(tabla.getColumnName(c));
        }
        List<Object[]> filas = new ArrayList<>();
        for (int r = 0; r < tabla.getRowCount(); r++) {
            Object[] f = new Object[tabla.getColumnCount()];
            for (int c = 0; c < f.length; c++) {
                f[c] = tabla.getValueAt(r, c);
            }
            filas.add(f);
        }
        try {
            escribir(destino, hoja, enc, filas);
            JOptionPane.showMessageDialog(padre, "Se exportaron " + filas.size() + " filas a\n" + destino,
                    "Exportar a Excel", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(padre, "No se pudo guardar el archivo:\n" + ex.getMessage(),
                    "Exportar a Excel", JOptionPane.ERROR_MESSAGE);
        }
    }
}
