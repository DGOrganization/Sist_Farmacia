package Vista;

import java.awt.Component;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JOptionPane;
import modelo.Errores;
import modelo.Precio_modelo;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Formato del inventario en Excel: el mismo archivo sirve para exportar y para importar.
 * Columnas: Código, Producto, Descripción, Categoría, Bodega, Unidad, Existencia, Mínimo,
 * Máximo, Vencimiento, Precio 1, Precio 2, ...
 */
public final class ExcelInventario {

    static final List<String> COLUMNAS = List.of("Código", "Producto", "Descripción", "Categoría", "Bodega", "Unidad",
            "Existencia", "Mínimo", "Máximo", "Vencimiento", "Código de barras", "Principio activo", "Requiere receta");

    private ExcelInventario() {
    }

    /** Pregunta dónde guardar y exporta todo el inventario activo con sus precios. */
    public static void exportar(Component padre) {
        Path destino = Excel.elegirDestino(padre, "Inventario");
        if (destino != null) {
            try {
                int n = exportar(destino);
                JOptionPane.showMessageDialog(padre, "Se exportaron " + n + " productos a\n" + destino
                        + "\n\nPuede modificar el archivo y volver a cargarlo en Procesos > Importar desde Excel.",
                        "Exportar a Excel", JOptionPane.INFORMATION_MESSAGE);
            } catch (SQLException ex) {
                Errores.mostrar(padre, ex);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(padre, "No se pudo guardar el archivo:\n" + ex.getMessage(),
                        "Exportar a Excel", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    public static int exportar(Path destino) throws SQLException, IOException {
        List<Object[]> inv = Precio_modelo.Inventario();
        int maxPrecios = 1;
        for (Object[] f : inv) {
            maxPrecios = Math.max(maxPrecios, ((Object[]) f[11]).length);
        }
        List<String> enc = new ArrayList<>(COLUMNAS);
        for (int i = 1; i <= maxPrecios; i++) {
            enc.add("Precio " + i);
        }
        List<Object[]> filas = new ArrayList<>();
        for (Object[] f : inv) {
            Object[] precios = (Object[]) f[11];
            Object[] fila = new Object[enc.size()];
            // Base sin actualizar: sin código de barras, principio activo ni receta.
            boolean nuevas = f.length > 14;
            System.arraycopy(new Object[]{f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8], f[9], Ui.fecha(f[10]),
                nuevas ? f[12] : null, nuevas ? f[13] : null, nuevas && Boolean.TRUE.equals(f[14]) ? "Sí" : "No"}, 0, fila, 0, 13);
            System.arraycopy(precios, 0, fila, COLUMNAS.size(), precios.length);
            filas.add(fila);
        }
        Excel.escribir(destino, "Inventario", enc, filas);
        return filas.size();
    }

    /**
     * Lee el archivo y lo convierte en las filas que recibe importarinventario().
     * Si conExistencias es falso, la columna Existencia solo se usa para productos nuevos.
     */
    public static JSONArray leer(Path archivo, boolean conExistencias) throws IOException {
        List<List<Object>> hoja = Excel.leer(archivo);
        int encabezado = -1;
        Map<String, Integer> col = new HashMap<>();
        List<Integer> colPrecios = new ArrayList<>();
        for (int r = 0; r < hoja.size() && encabezado < 0; r++) {
            List<Object> fila = hoja.get(r);
            for (int c = 0; c < fila.size(); c++) {
                String n = fila.get(c) == null ? "" : Ui.normalizar(fila.get(c).toString());
                String clave = switch (n) {
                    case "codigo", "cod", "codigo interno" -> "codigo";
                    case "producto", "nombre", "articulo" -> "producto";
                    case "descripcion" -> "descripcion";
                    case "categoria" -> "categoria";
                    case "bodega", "sucursal" -> "bodega";
                    case "unidad" -> "unidad";
                    case "existencia", "stock", "cantidad" -> "existencia";
                    case "minimo", "stock minimo", "existencia minima" -> "minimo";
                    case "maximo", "stock maximo", "existencia maxima" -> "maximo";
                    case "vencimiento", "vence", "fecha de vencimiento" -> "vencimiento";
                    case "codigo de barras", "codigo barras", "barras", "ean", "upc" -> "codigobarras";
                    case "principio activo", "sustancia activa", "generico", "nombre generico" -> "principioactivo";
                    case "requiere receta", "receta", "con receta", "controlado" -> "receta";
                    default -> n.startsWith("precio") ? "precio" : null;
                };
                if ("precio".equals(clave)) {
                    colPrecios.add(c);
                } else if (clave != null) {
                    col.putIfAbsent(clave, c);
                }
            }
            if (col.containsKey("codigo") || col.containsKey("producto")) {
                encabezado = r;
            } else {
                col.clear();
                colPrecios.clear();
            }
        }
        if (encabezado < 0) {
            throw new IOException("No se encontró la fila de encabezados (Código, Producto, Categoría, ...).\n"
                    + "Exporte el inventario para obtener un archivo con el formato correcto.");
        }
        JSONArray filas = new JSONArray();
        for (int r = encabezado + 1; r < hoja.size(); r++) {
            List<Object> fila = hoja.get(r);
            if (fila.stream().allMatch(v -> v == null || v.toString().isBlank())) {
                continue;
            }
            JSONObject o = new JSONObject();
            o.put("fila", r + 1);
            for (Map.Entry<String, Integer> e : col.entrySet()) {
                Object v = e.getValue() < fila.size() ? fila.get(e.getValue()) : null;
                String texto = "codigobarras".equals(e.getKey()) ? textoTal(v) : texto(v, "vencimiento".equals(e.getKey()));
                if (texto != null) {
                    o.put(e.getKey(), texto);
                }
            }
            JSONArray precios = new JSONArray();
            for (int c : colPrecios) {
                String p = c < fila.size() ? texto(fila.get(c), false) : null;
                if (p != null) {
                    precios.put(p);
                }
            }
            if (!precios.isEmpty()) {
                o.put("precios", precios);
            }
            if (!conExistencias) {
                o.put("existenciaNueva", o.optString("existencia", null));
                o.remove("existencia");
            }
            filas.put(o);
        }
        return filas;
    }

    /** El código de barras se lee tal cual (conserva los ceros a la izquierda). */
    private static String textoTal(Object v) {
        if (v == null) {
            return null;
        }
        String s = v instanceof BigDecimal b ? b.stripTrailingZeros().toPlainString() : v.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static String texto(Object v, boolean esFecha) {
        if (v == null) {
            return null;
        }
        if (v instanceof LocalDate d) {
            return d.toString();
        }
        if (v instanceof BigDecimal b) {
            if (esFecha && b.signum() > 0 && b.compareTo(BigDecimal.valueOf(2958465)) <= 0) {
                // Fecha guardada como número de serie de Excel (días desde el 30/12/1899).
                return LocalDate.of(1899, 12, 30).plusDays(b.longValue()).toString();
            }
            return b.stripTrailingZeros().toPlainString();
        }
        String s = v.toString().trim();
        if (s.isEmpty()) {
            return null;
        }
        if (esFecha) {
            for (String patron : new String[]{"d/M/yyyy", "d-M-yyyy", "yyyy-M-d"}) {
                try {
                    return LocalDate.parse(s, DateTimeFormatter.ofPattern(patron)).toString();
                } catch (DateTimeParseException ex) {
                    // probar el siguiente formato
                }
            }
        } else {
            BigDecimal n = Ui.numero(s);
            if (n != null && s.matches("[$]?\\s*-?[0-9][0-9,]*(\\.[0-9]+)?")) {
                return n.stripTrailingZeros().toPlainString();
            }
        }
        return s;
    }
}
