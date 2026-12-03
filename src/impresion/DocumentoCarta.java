package impresion;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.util.ArrayList;
import java.util.List;

/**
 * Factura o Comprobante de Crédito Fiscal en hoja carta: datos de la empresa,
 * número y fecha, datos del cliente, detalle de productos y totales. Si el
 * detalle no cabe en una hoja continúa en las siguientes.
 */
public class DocumentoCarta extends Documento {

    public record Item(String cantidad, String descripcion, String precio, String importe) {
    }

    public record Dato(String etiqueta, String valor) {
    }

    private static final double MARGEN = 40;
    private static final double FILA = 15;
    private static final double ESPACIO_TOTALES = 120;
    private static final double PIE = 28;

    private final String titulo;
    private final String nombreDocumento;
    private final String numero;
    private final String fecha;
    private final List<String> empresa;
    private final List<Dato> cliente = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private final List<Dato> totales = new ArrayList<>();
    private String letras = "";
    private String atendio = "";
    private boolean anulado;

    /**
     * @param nombreDocumento texto del recuadro, por ejemplo "FACTURA"
     * @param empresa primera línea el nombre; las demás, dirección, teléfonos, NIT y NRC
     */
    public DocumentoCarta(String titulo, String nombreDocumento, String numero, String fecha, List<String> empresa) {
        this.titulo = titulo;
        this.nombreDocumento = nombreDocumento;
        this.numero = numero;
        this.fecha = fecha;
        this.empresa = empresa;
    }

    public DocumentoCarta cliente(String etiqueta, String valor) {
        cliente.add(new Dato(etiqueta, valor == null ? "" : valor));
        return this;
    }

    public DocumentoCarta item(String cantidad, String descripcion, String precio, String importe) {
        items.add(new Item(cantidad, descripcion, precio, importe));
        return this;
    }

    public DocumentoCarta total(String etiqueta, String valor) {
        totales.add(new Dato(etiqueta, valor));
        return this;
    }

    public DocumentoCarta letras(String texto) {
        this.letras = texto == null ? "" : texto;
        return this;
    }

    public DocumentoCarta atendio(String nombre) {
        this.atendio = nombre == null ? "" : nombre;
        return this;
    }

    public DocumentoCarta anulado(boolean valor) {
        this.anulado = valor;
        return this;
    }

    public List<Item> getItems() {
        return items;
    }

    public List<Dato> getCliente() {
        return cliente;
    }

    public List<Dato> getTotales() {
        return totales;
    }

    @Override
    public PageFormat formato() {
        Paper papel = new Paper();
        papel.setSize(612, 792); // carta: 8.5 x 11 pulgadas
        papel.setImageableArea(MARGEN, MARGEN, 612 - 2 * MARGEN, 792 - 2 * MARGEN);
        PageFormat pf = new PageFormat();
        pf.setPaper(papel);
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

    private double inicioTabla() {
        int filasCliente = (cliente.size() + 1) / 2;
        return MARGEN + 100 + filasCliente * 15 + 22;
    }

    private int filasPorPagina() {
        double disponible = 792 - MARGEN - PIE - ESPACIO_TOTALES - inicioTabla() - 20;
        return Math.max(5, (int) (disponible / FILA));
    }

    @Override
    public int paginas() {
        return Math.max(1, (items.size() + filasPorPagina() - 1) / filasPorPagina());
    }

    @Override
    public int print(Graphics g, PageFormat pf, int pagina) {
        if (pagina >= paginas()) {
            return NO_SUCH_PAGE;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(Color.BLACK);
        double izq = MARGEN, der = 612 - MARGEN, ancho = der - izq;

        // Empresa
        double y = MARGEN + 14;
        for (int i = 0; i < empresa.size(); i++) {
            g2.setFont(new Font(Font.SANS_SERIF, i == 0 ? Font.BOLD : Font.PLAIN, i == 0 ? 15 : 9));
            texto(g2, recortar(g2, empresa.get(i), 330), izq, y);
            y += i == 0 ? 16 : 12;
        }

        // Recuadro con el tipo de documento, número y fecha
        double cx = der - 190, cy = MARGEN, cw = 190, ch = 84;
        g2.setStroke(new BasicStroke(1.2f));
        g2.drawRoundRect((int) cx, (int) cy, (int) cw, (int) ch, 10, 10);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        double ty = cy + 18;
        for (String parte : nombreDocumento.split("\n")) {
            centrado(g2, parte, cx, cw, ty);
            ty += 13;
        }
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        centrado(g2, "N° " + numero, cx, cw, ty + 6);
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 10));
        centrado(g2, "Fecha: " + fecha, cx, cw, cy + ch - 8);

        // Cliente (dos columnas)
        double by = MARGEN + 96;
        int filas = (cliente.size() + 1) / 2;
        double bh = filas * 15 + 8;
        g2.setStroke(new BasicStroke(0.8f));
        g2.drawRect((int) izq, (int) by, (int) ancho, (int) bh);
        for (int i = 0; i < cliente.size(); i++) {
            Dato d = cliente.get(i);
            double colX = izq + 6 + (i % 2) * (ancho / 2);
            double filaY = by + 15 + (i / 2) * 15;
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
            String etiqueta = d.etiqueta() + ": ";
            texto(g2, etiqueta, colX, filaY);
            double ew = g2.getFontMetrics().stringWidth(etiqueta);
            g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
            texto(g2, recortar(g2, d.valor(), ancho / 2 - 12 - ew), colX + ew, filaY);
        }

        // Detalle
        double[] col = {izq, izq + 55, der - 175, der - 90, der};
        double tablaY = inicioTabla();
        g2.setColor(new Color(225, 225, 225));
        g2.fillRect((int) izq, (int) tablaY, (int) ancho, 18);
        g2.setColor(Color.BLACK);
        g2.drawRect((int) izq, (int) tablaY, (int) ancho, 18);
        g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
        String[] cabeceras = {"Cant.", "Descripción", "Precio unitario", "Ventas gravadas"};
        for (int c = 0; c < 4; c++) {
            centrado(g2, cabeceras[c], col[c], col[c + 1] - col[c], tablaY + 12.5);
        }
        int porPagina = filasPorPagina();
        int desde = pagina * porPagina, hasta = Math.min(items.size(), desde + porPagina);
        double fy = tablaY + 18;
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
        for (int i = desde; i < hasta; i++) {
            Item it = items.get(i);
            double base = fy + 11;
            derecha(g2, it.cantidad(), col[1] - 6, base);
            texto(g2, recortar(g2, it.descripcion(), col[2] - col[1] - 10), col[1] + 5, base);
            derecha(g2, it.precio(), col[3] - 6, base);
            derecha(g2, it.importe(), col[4] - 6, base);
            fy += FILA;
        }
        double finTabla = tablaY + 18 + porPagina * FILA;
        g2.drawRect((int) izq, (int) (tablaY + 18), (int) ancho, (int) (finTabla - tablaY - 18));
        for (int c = 1; c < 4; c++) {
            g2.drawLine((int) col[c], (int) tablaY, (int) col[c], (int) finTabla);
        }

        boolean ultima = pagina == paginas() - 1;
        if (ultima) {
            // Totales a la derecha, valor en letras a la izquierda
            double ty2 = finTabla;
            for (int i = 0; i < totales.size(); i++) {
                Dato t = totales.get(i);
                boolean finalTotal = i == totales.size() - 1;
                g2.setFont(new Font(Font.SANS_SERIF, finalTotal ? Font.BOLD : Font.PLAIN, finalTotal ? 11 : 9));
                g2.drawRect((int) col[3], (int) ty2, (int) (col[4] - col[3]), 16);
                derecha(g2, t.etiqueta(), col[3] - 6, ty2 + 12);
                derecha(g2, t.valor(), col[4] - 6, ty2 + 12);
                ty2 += 16;
            }
            g2.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 9));
            texto(g2, "Son:", izq, finTabla + 14);
            g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
            double ly = finTabla + 14;
            for (String l : partirPorAncho(g2, letras, col[2] - izq - 40)) {
                texto(g2, l, izq + 26, ly);
                ly += 12;
            }
            if (!atendio.isBlank()) {
                texto(g2, "Atendió: " + atendio, izq, Math.max(ly, finTabla + 14) + 8);
            }
        } else {
            g2.setFont(new Font(Font.SANS_SERIF, Font.ITALIC, 9));
            derecha(g2, "Continúa en la página siguiente", der, finTabla + 14);
        }

        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 8));
        centrado(g2, "Página " + (pagina + 1) + " de " + paginas(), izq, ancho, 792 - MARGEN);

        if (anulado) {
            Graphics2D sello = (Graphics2D) g2.create();
            sello.setColor(new Color(200, 0, 0, 110));
            sello.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 90));
            sello.transform(AffineTransform.getRotateInstance(-Math.PI / 6, 306, 420));
            centrado(sello, "ANULADO", 0, 612, 450);
            sello.dispose();
        }
        g2.dispose();
        return PAGE_EXISTS;
    }

    private static void texto(Graphics2D g, String s, double x, double y) {
        g.drawString(s == null ? "" : s, (float) x, (float) y);
    }

    private static void centrado(Graphics2D g, String s, double x, double w, double y) {
        texto(g, s, x + (w - g.getFontMetrics().stringWidth(s)) / 2, y);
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

    private static List<String> partirPorAncho(Graphics2D g, String texto, double max) {
        List<String> res = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        FontMetrics fm = g.getFontMetrics();
        for (String palabra : texto.split(" +")) {
            String prueba = actual.length() == 0 ? palabra : actual + " " + palabra;
            if (fm.stringWidth(prueba) > max && actual.length() > 0) {
                res.add(actual.toString());
                actual = new StringBuilder(palabra);
            } else {
                actual = new StringBuilder(prueba);
            }
        }
        if (actual.length() > 0) {
            res.add(actual.toString());
        }
        return res;
    }
}
