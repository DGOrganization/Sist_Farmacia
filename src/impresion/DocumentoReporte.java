package impresion;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Reporte en hoja carta (vertical u horizontal): logo y datos de la empresa, título, período o
 * filtros, tabla con encabezado repetido en cada página, filas de totales y "Página x de y".
 * Las columnas toman el ancho de su contenido y, si no caben, se reducen recortando el texto.
 */
public class DocumentoReporte extends Documento {

    private static final double MARGEN = 36;
    private static final double FILA = 14;
    private static final double ENCABEZADO_TABLA = 18;
    private static final Font LETRA = new Font(Font.SANS_SERIF, Font.PLAIN, 8);
    private static final Font NEGRITA = new Font(Font.SANS_SERIF, Font.BOLD, 8);

    private final String titulo;
    private final String subtitulo;
    private final String[] columnas;
    private final boolean[] derecha;
    private final List<String[]> filas = new ArrayList<>();
    private final List<String[]> totales = new ArrayList<>();
    private final List<String> notas = new ArrayList<>();
    private final boolean horizontal;
    private List<String> empresa = Comprobantes.encabezadoEmpresa();
    private BufferedImage logo = Logo.imagen();
    private final String generado = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy hh:mm a"));
    private double[] anchos;

    /**
     * @param derecha columnas numéricas (alineadas a la derecha)
     * @param horizontal hoja carta acostada, para reportes con muchas columnas
     */
    public DocumentoReporte(String titulo, String subtitulo, String[] columnas, boolean[] derecha, boolean horizontal) {
        this.titulo = titulo;
        this.subtitulo = subtitulo == null ? "" : subtitulo;
        this.columnas = columnas;
        this.derecha = derecha;
        this.horizontal = horizontal;
    }

    public DocumentoReporte fila(String... valores) {
        filas.add(valores);
        anchos = null;
        return this;
    }

    /** Fila en negrita al final del reporte (totales). */
    public DocumentoReporte total(String... valores) {
        totales.add(valores);
        anchos = null;
        return this;
    }

    /** Línea de texto debajo de la tabla (resumen, observaciones). */
    public DocumentoReporte nota(String texto) {
        notas.add(texto);
        return this;
    }

    public DocumentoReporte empresa(List<String> lineas, BufferedImage imagen) {
        this.empresa = lineas;
        this.logo = imagen;
        return this;
    }

    public List<String[]> getFilas() {
        return filas;
    }

    public List<String[]> getTotales() {
        return totales;
    }

    public boolean isHorizontal() {
        return horizontal;
    }

    @Override
    public PageFormat formato() {
        Paper papel = new Paper();
        papel.setSize(612, 792);
        papel.setImageableArea(MARGEN, MARGEN, 612 - 2 * MARGEN, 792 - 2 * MARGEN);
        PageFormat pf = new PageFormat();
        pf.setPaper(papel);
        pf.setOrientation(horizontal ? PageFormat.LANDSCAPE : PageFormat.PORTRAIT);
        return pf;
    }

    @Override
    public boolean esTicket() {
        return false;
    }

    @Override
    public String titulo() {
        return titulo;
    }

    private double anchoPagina() {
        return horizontal ? 792 : 612;
    }

    private double altoPagina() {
        return horizontal ? 612 : 792;
    }

    private double inicioTabla() {
        return MARGEN + Math.max(64, 16 + empresa.size() * 11) + 26;
    }

    private int filasPorPagina() {
        double disponible = altoPagina() - MARGEN - 22 - inicioTabla() - ENCABEZADO_TABLA;
        return Math.max(5, (int) (disponible / FILA));
    }

    /** Las filas de datos y de totales ocupan renglones; las notas, el espacio que dejan al final. */
    private int renglones() {
        return filas.size() + totales.size() + (notas.isEmpty() ? 0 : notas.size() + 1);
    }

    @Override
    public int paginas() {
        return Math.max(1, (renglones() + filasPorPagina() - 1) / filasPorPagina());
    }

    /** Ancho de cada columna según su contenido, ajustado al ancho de la hoja. */
    private double[] anchos(Graphics2D g) {
        if (anchos != null) {
            return anchos;
        }
        double disponible = anchoPagina() - 2 * MARGEN;
        double[] a = new double[columnas.length];
        FontMetrics fn = g.getFontMetrics(NEGRITA);
        FontMetrics fl = g.getFontMetrics(LETRA);
        for (int c = 0; c < columnas.length; c++) {
            a[c] = fn.stringWidth(columnas[c]);
        }
        List<String[]> todas = new ArrayList<>(filas);
        todas.addAll(totales);
        for (String[] f : todas) {
            for (int c = 0; c < columnas.length && c < f.length; c++) {
                a[c] = Math.max(a[c], (totales.contains(f) ? fn : fl).stringWidth(f[c] == null ? "" : f[c]));
            }
        }
        double suma = 0;
        for (int c = 0; c < a.length; c++) {
            a[c] = Math.min(a[c], disponible * 0.45) + 10;
            suma += a[c];
        }
        if (suma > disponible) {
            // Se reducen primero las columnas de texto (las numéricas deben leerse completas).
            double fijas = 0, texto = 0;
            for (int c = 0; c < a.length; c++) {
                if (derecha[c]) {
                    fijas += a[c];
                } else {
                    texto += a[c];
                }
            }
            double factorTexto = texto > 0 ? Math.max(0.2, (disponible - fijas) / texto) : 1;
            suma = 0;
            for (int c = 0; c < a.length; c++) {
                if (!derecha[c]) {
                    a[c] *= factorTexto;
                }
                suma += a[c];
            }
            if (suma > disponible) {
                for (int c = 0; c < a.length; c++) {
                    a[c] *= disponible / suma;
                }
            }
        } else {
            // Sobra espacio: se reparte entre las columnas de texto.
            int nTexto = 0;
            for (boolean d : derecha) {
                nTexto += d ? 0 : 1;
            }
            for (int c = 0; c < a.length; c++) {
                if (nTexto == 0 || !derecha[c]) {
                    a[c] += (disponible - suma) / (nTexto == 0 ? a.length : nTexto);
                }
            }
        }
        anchos = a;
        return a;
    }

    @Override
    public int print(Graphics g, PageFormat pf, int pagina) {
        if (pagina >= paginas()) {
            return NO_SUCH_PAGE;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.setColor(Color.BLACK);
        double izq = MARGEN, der = anchoPagina() - MARGEN, ancho = der - izq;

        // Logo y empresa a la izquierda; título a la derecha.
        double x = izq;
        if (logo != null) {
            double alto = 54, w = logo.getWidth() * alto / logo.getHeight();
            if (w > 110) {
                alto = alto * 110 / w;
                w = 110;
            }
            g2.drawImage(logo, (int) izq, (int) MARGEN, (int) w, (int) alto, null);
            x = izq + w + 10;
        }
        double y = MARGEN + 12;
        for (int i = 0; i < empresa.size(); i++) {
            g2.setFont(new Font(Font.SANS_SERIF, i == 0 ? Font.BOLD : Font.PLAIN, i == 0 ? 13 : 8));
            texto(g2, recortar(g2, empresa.get(i), ancho * 0.5), x, y);
            y += i == 0 ? 13 : 10;
        }
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        derecha(g2, recortar(g2, titulo, ancho * 0.45), der, MARGEN + 14);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
        double sy = MARGEN + 28;
        for (String linea : subtitulo.split("\n")) {
            derecha(g2, recortar(g2, linea, ancho * 0.45), der, sy);
            sy += 11;
        }
        g2.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 7));
        derecha(g2, "Generado el " + generado, der, Math.max(sy, MARGEN + 50) + 2);

        double tablaY = inicioTabla();
        g2.setStroke(new BasicStroke(1f));
        g2.drawLine((int) izq, (int) (tablaY - 8), (int) der, (int) (tablaY - 8));

        // Encabezado de la tabla
        double[] a = anchos(g2);
        g2.setColor(new Color(225, 225, 225));
        g2.fillRect((int) izq, (int) tablaY, (int) ancho, (int) ENCABEZADO_TABLA);
        g2.setColor(Color.BLACK);
        g2.setStroke(new BasicStroke(0.6f));
        g2.drawRect((int) izq, (int) tablaY, (int) ancho, (int) ENCABEZADO_TABLA);
        g2.setFont(NEGRITA);
        double cx = izq;
        for (int c = 0; c < columnas.length; c++) {
            celda(g2, columnas[c], cx, a[c], tablaY + 12, derecha[c]);
            cx += a[c];
        }

        int porPagina = filasPorPagina();
        int desde = pagina * porPagina, hasta = Math.min(renglones(), desde + porPagina);
        double fy = tablaY + ENCABEZADO_TABLA;
        for (int r = desde; r < hasta; r++) {
            if (r < filas.size()) {
                if ((r - desde) % 2 == 1) {
                    g2.setColor(new Color(244, 244, 244));
                    g2.fillRect((int) izq, (int) fy, (int) ancho, (int) FILA);
                    g2.setColor(Color.BLACK);
                }
                g2.setFont(LETRA);
                fila(g2, filas.get(r), a, izq, fy);
            } else if (r < filas.size() + totales.size()) {
                if (r == filas.size()) {
                    g2.setStroke(new BasicStroke(0.9f));
                    g2.drawLine((int) izq, (int) fy, (int) der, (int) fy);
                }
                g2.setFont(NEGRITA);
                fila(g2, totales.get(r - filas.size()), a, izq, fy);
            } else {
                int n = r - filas.size() - totales.size() - 1;
                if (n >= 0) {
                    g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
                    texto(g2, recortar(g2, notas.get(n), ancho), izq, fy + 10);
                }
            }
            fy += FILA;
        }
        if (filas.isEmpty() && pagina == 0) {
            g2.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 9));
            texto(g2, "No hay datos para los filtros elegidos.", izq + 4, tablaY + ENCABEZADO_TABLA + 11);
        }

        g2.setStroke(new BasicStroke(0.5f));
        g2.setColor(Color.GRAY);
        g2.drawLine((int) izq, (int) (altoPagina() - MARGEN - 12), (int) der, (int) (altoPagina() - MARGEN - 12));
        g2.setColor(Color.BLACK);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 8));
        texto(g2, recortar(g2, empresa.isEmpty() ? "" : empresa.get(0) + " - " + titulo, ancho * 0.7), izq, altoPagina() - MARGEN);
        derecha(g2, "Página " + (pagina + 1) + " de " + paginas(), der, altoPagina() - MARGEN);
        g2.dispose();
        return PAGE_EXISTS;
    }

    private void fila(Graphics2D g2, String[] valores, double[] a, double izq, double fy) {
        double cx = izq;
        for (int c = 0; c < columnas.length; c++) {
            celda(g2, c < valores.length ? valores[c] : "", cx, a[c], fy + 10, derecha[c]);
            cx += a[c];
        }
    }

    private static void celda(Graphics2D g, String s, double x, double w, double y, boolean aDerecha) {
        String t = recortar(g, s, w - 8);
        if (aDerecha) {
            derecha(g, t, x + w - 4, y);
        } else {
            texto(g, t, x + 4, y);
        }
    }

    private static void texto(Graphics2D g, String s, double x, double y) {
        g.drawString(s == null ? "" : s, (float) x, (float) y);
    }

    private static void derecha(Graphics2D g, String s, double x, double y) {
        texto(g, s, x - g.getFontMetrics().stringWidth(s == null ? "" : s), y);
    }

    private static String recortar(Graphics2D g, String s, double max) {
        if (s == null) {
            return "";
        }
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(s) <= max) {
            return s;
        }
        while (!s.isEmpty() && fm.stringWidth(s + "…") > max) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }
}
