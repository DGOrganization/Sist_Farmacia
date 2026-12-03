package impresion;

import configuracion.Terminal;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * Ticket para impresora térmica de 58 u 80 mm. Se arma por líneas de texto de
 * ancho fijo (32 o 42 caracteres) y se imprime con letra monoespaciada.
 */
public class Ticket extends Documento {

    private record Linea(String texto, char alineacion, boolean negrita) {
    }

    private final String titulo;
    private final int anchoMm;
    private final int columnas;
    private final List<Linea> lineas = new ArrayList<>();
    private static final DecimalFormat DINERO = new DecimalFormat("$#,##0.00");

    public Ticket(String titulo) {
        this(titulo, Terminal.getAnchoTicket());
    }

    public Ticket(String titulo, int anchoMm) {
        this.titulo = titulo;
        this.anchoMm = anchoMm == 58 ? 58 : 80;
        this.columnas = this.anchoMm == 58 ? 32 : 42;
    }

    public int getColumnas() {
        return columnas;
    }

    public static String dinero(BigDecimal monto) {
        return DINERO.format(monto == null ? BigDecimal.ZERO : monto);
    }

    /** Texto alineado a la izquierda; si no cabe, se parte en varias líneas. */
    public Ticket texto(String texto) {
        return agregar(texto, 'L', false);
    }

    public Ticket centro(String texto) {
        return agregar(texto, 'C', false);
    }

    public Ticket titulo(String texto) {
        return agregar(texto, 'C', true);
    }

    public Ticket negrita(String texto) {
        return agregar(texto, 'L', true);
    }

    public Ticket separador() {
        lineas.add(new Linea("-".repeat(columnas), 'L', false));
        return this;
    }

    public Ticket blanco() {
        lineas.add(new Linea("", 'L', false));
        return this;
    }

    /** Etiqueta a la izquierda y valor a la derecha en la misma línea. */
    public Ticket fila(String etiqueta, String valor) {
        return fila(etiqueta, valor, false);
    }

    public Ticket fila(String etiqueta, String valor, boolean negrita) {
        valor = valor == null ? "" : valor;
        etiqueta = etiqueta == null ? "" : etiqueta;
        int espacio = columnas - valor.length() - 1;
        if (etiqueta.length() > espacio) {
            agregar(etiqueta, 'L', negrita);
            lineas.add(new Linea(rellenar("", columnas - valor.length()) + valor, 'L', negrita));
        } else {
            lineas.add(new Linea(rellenar(etiqueta, columnas - valor.length()) + valor, 'L', negrita));
        }
        return this;
    }

    private static String rellenar(String texto, int ancho) {
        return texto.length() >= ancho ? texto : texto + " ".repeat(ancho - texto.length());
    }

    private Ticket agregar(String texto, char alineacion, boolean negrita) {
        if (texto == null) {
            texto = "";
        }
        for (String parrafo : texto.split("\\R", -1)) {
            for (String linea : partir(parrafo.strip(), columnas)) {
                lineas.add(new Linea(linea, alineacion, negrita));
            }
        }
        return this;
    }

    /** Parte un texto en líneas de como máximo {@code ancho} caracteres, sin cortar palabras si se puede. */
    static List<String> partir(String texto, int ancho) {
        List<String> res = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        for (String palabra : texto.split(" +")) {
            while (palabra.length() > ancho) {
                if (actual.length() > 0) {
                    res.add(actual.toString());
                    actual.setLength(0);
                }
                res.add(palabra.substring(0, ancho));
                palabra = palabra.substring(ancho);
            }
            if (actual.length() > 0 && actual.length() + 1 + palabra.length() > ancho) {
                res.add(actual.toString());
                actual.setLength(0);
            }
            if (actual.length() > 0) {
                actual.append(' ');
            }
            actual.append(palabra);
        }
        res.add(actual.toString());
        return res;
    }

    /** Líneas tal como se imprimen (para pruebas y para mostrar en pantalla). */
    public List<String> lineasDeTexto() {
        List<String> res = new ArrayList<>();
        for (Linea l : lineas) {
            res.add(l.texto());
        }
        return res;
    }

    private double anchoImprimible() {
        return mm(anchoMm == 58 ? 48 : 72);
    }

    private double tamanoLetra() {
        // Las fuentes monoespaciadas usan ~0.6 del tamaño por carácter.
        return anchoImprimible() / (columnas * 0.6);
    }

    @Override
    public PageFormat formato() {
        double ancho = mm(anchoMm);
        double margenSuperior = mm(3);
        double alto = margenSuperior * 2 + (lineas.size() + 3) * tamanoLetra() * 1.25;
        Paper papel = new Paper();
        papel.setSize(ancho, alto);
        papel.setImageableArea((ancho - anchoImprimible()) / 2, margenSuperior, anchoImprimible(), alto - margenSuperior * 2);
        PageFormat pf = new PageFormat();
        pf.setPaper(papel);
        pf.setOrientation(PageFormat.PORTRAIT);
        return pf;
    }

    @Override
    public boolean esTicket() {
        return true;
    }

    @Override
    public String titulo() {
        return titulo;
    }

    @Override
    public int paginas() {
        return 1;
    }

    @Override
    public int print(Graphics g, PageFormat pf, int pagina) {
        if (pagina > 0) {
            return NO_SUCH_PAGE;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.translate(pf.getImageableX(), pf.getImageableY());
        double ancho = pf.getImageableWidth();
        Font base = new Font(Font.MONOSPACED, Font.PLAIN, 10);
        // Ajusta el tamaño para que entren exactamente las columnas del ticket.
        float tamano = (float) (10 * ancho / (g2.getFontMetrics(base).charWidth('M') * columnas));
        Font normal = base.deriveFont(tamano);
        Font gruesa = normal.deriveFont(Font.BOLD);
        double alto = tamano * 1.25;
        double y = alto;
        for (Linea l : lineas) {
            g2.setFont(l.negrita() ? gruesa : normal);
            FontMetrics fm = g2.getFontMetrics();
            int w = fm.stringWidth(l.texto());
            double x = switch (l.alineacion()) {
                case 'C' -> (ancho - w) / 2;
                case 'R' -> ancho - w;
                default -> 0;
            };
            g2.drawString(l.texto(), (float) Math.max(0, x), (float) y);
            y += alto;
        }
        g2.dispose();
        return PAGE_EXISTS;
    }
}
