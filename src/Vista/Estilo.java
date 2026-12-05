package Vista;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.extras.FlatSVGIcon;
import java.awt.AWTEvent;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.HierarchyEvent;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.AbstractButton;
import javax.swing.CellRendererPane;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDesktopPane;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.border.TitledBorder;
import javax.swing.plaf.UIResource;
import javax.swing.text.JTextComponent;

/**
 * Estilo visual común de todas las pantallas, sin tocar los formularios de NetBeans.
 * <p>
 * Cada ventana o pantalla interna se ajusta justo antes de mostrarse:
 * <ul>
 * <li>Tipografía única: Tahoma, Segoe UI, Trebuchet… pasan a la fuente del sistema, en proporción
 * al tamaño de texto elegido.</li>
 * <li>Colores por función: las barras grises o verdes de botones pasan a una banda neutra con una
 * línea fina; los encabezados azules usan el color de acento; los textos rojos, verdes o azules usan
 * los colores de peligro, éxito o acento del tema (se leen bien en claro y en oscuro).</li>
 * <li>Íconos: minimalistas de línea (SVG de un solo color que sigue al tema), clásicos (los de
 * siempre) o sin íconos (solo texto; los botones que no tienen texto conservan su ícono).</li>
 * <li>Tablas más aireadas: filas más altas, sin líneas verticales y filas alternas suaves.</li>
 * <li>El botón principal de cada formulario (Guardar, Aceptar, Entrar…) se destaca con el acento.</li>
 * </ul>
 * Se guardan los valores originales de cada componente para poder volver a aplicar el estilo al
 * cambiar de tema, de íconos o de tamaño de texto sin reiniciar.
 */
public final class Estilo {

    /** Cómo se muestran los íconos de botones, menús y etiquetas. */
    public enum Iconos {
        MINIMALISTAS("Minimalistas"), CLASICOS("Clásicos"), NINGUNO("Sin íconos");

        private final String texto;

        Iconos(String texto) {
            this.texto = texto;
        }

        @Override
        public String toString() {
            return texto;
        }

        public static Iconos de(String valor) {
            for (Iconos i : values()) {
                if (i.name().equalsIgnoreCase(valor == null ? "" : valor.trim())) {
                    return i;
                }
            }
            return MINIMALISTAS;
        }
    }

    /** Nombre del ícono de línea (src/Iconos/linea) para un componente que no lo deduce de su ícono. */
    public static final String ICONO_LINEA = "estilo.iconoLinea";
    /** "primario" (botón destacado con el acento) o "peligro" (ícono en rojo). */
    public static final String ROL = "estilo.rol";
    /** Pone true para que el estilo no toque el componente (ni sus hijos). */
    public static final String EXCLUIR = "estilo.excluir";

    private static final String DATOS = "estilo.datos";
    private static final String HECHO = "estilo.hecho";
    private static final Set<String> FAMILIAS = Set.of("tahoma", "trebuchet ms", "segoe ui", "lucida sans",
            "lucida grande", "arial", "verdana", "calibri", "dialog", "sansserif", "microsoft sans serif");
    private static final Set<String> PRIMARIOS = Set.of("save", "okay", "select", "cerrarventa", "login");
    private static final Set<String> PELIGRO = Set.of("delete", "del", "crossdelete");
    private static final Pattern PNG = Pattern.compile(".*/Iconos/([A-Za-z_\\-]+?)(?:_?\\d+x\\d+|\\d+)?\\.png$");

    private static Iconos iconos = Iconos.MINIMALISTAS;
    private static float escala = 1f;
    private static boolean instalado;
    private static final Map<String, Boolean> EXISTE = new HashMap<>();
    private static final Map<String, FlatSVGIcon> CACHE = new HashMap<>();
    private static final FlatSVGIcon.ColorFilter FILTRO = new FlatSVGIcon.ColorFilter((c, color) -> colorIcono(c));

    private Estilo() {
    }

    // ------------------------------------------------------------------ preferencias

    /** Empieza a ajustar cada ventana al mostrarse. Se llama una vez al iniciar. */
    public static synchronized void instalar() {
        iconos = Iconos.de(configuracion.Terminal.getIconos());
        escala = configuracion.Terminal.getTamanoTexto() / 100f;
        if (instalado) {
            return;
        }
        instalado = true;
        Toolkit.getDefaultToolkit().addAWTEventListener(e -> {
            if (e instanceof HierarchyEvent h && h.getComponent() == h.getChanged()
                    && (h.getChangeFlags() & (HierarchyEvent.DISPLAYABILITY_CHANGED | HierarchyEvent.SHOWING_CHANGED)) != 0
                    && h.getComponent().isDisplayable()) {
                alMostrar(h.getComponent());
            }
        }, AWTEvent.HIERARCHY_EVENT_MASK);
    }

    public static Iconos getIconos() {
        return iconos;
    }

    /** Cambia el modo de íconos en todas las ventanas abiertas (no lo guarda; ver Terminal). */
    public static void setIconos(Iconos modo) {
        iconos = modo == null ? Iconos.MINIMALISTAS : modo;
        reaplicarTodo();
    }

    /** Tamaño del texto en por ciento (100 normal). Se usa al volver a aplicar el estilo. */
    public static void setTamanoTexto(int porciento) {
        escala = porciento / 100f;
    }

    /** Vuelve a aplicar el estilo a todas las ventanas (después de cambiar de tema o de tamaño de texto). */
    public static void reaplicarTodo() {
        for (Window w : Window.getWindows()) {
            arbol(w, true);
            w.validate();
            w.repaint();
        }
    }

    // ------------------------------------------------------------------ colores del tema

    public static boolean oscuro() {
        return FlatLaf.isLafDark();
    }

    /** Acento para fondos con texto blanco (bandas, botón principal, selección). */
    public static Color acento() {
        return oscuro() ? new Color(0x0E7F74) : new Color(0x0F766E);
    }

    /** Acento para texto sobre el fondo normal (más claro en el tema oscuro). */
    public static Color acentoTexto() {
        return oscuro() ? new Color(0x3CC8B4) : new Color(0x0F766E);
    }

    public static Color peligro() {
        return oscuro() ? new Color(0xFF7B72) : new Color(0xC62828);
    }

    public static Color exito() {
        return oscuro() ? new Color(0x5FCB75) : new Color(0x1E7B34);
    }

    public static Color advertencia() {
        return oscuro() ? new Color(0xF2A93B) : new Color(0xB45309);
    }

    public static Color texto() {
        Color c = UIManager.getColor("Label.foreground");
        return c == null ? Color.DARK_GRAY : c;
    }

    public static Color textoSecundario() {
        return mezcla(texto(), panel(), 0.35f);
    }

    public static Color panel() {
        Color c = UIManager.getColor("Panel.background");
        return c == null ? new Color(0xF2F2F2) : c;
    }

    /** Fondo de las bandas de botones y barras de herramientas. */
    public static Color banda() {
        return oscuro() ? mezcla(panel(), Color.BLACK, 0.18f) : mezcla(panel(), new Color(0x1F2933), 0.055f);
    }

    public static Color linea() {
        return oscuro() ? mezcla(panel(), Color.WHITE, 0.12f) : mezcla(panel(), new Color(0x1F2933), 0.14f);
    }

    /** Color de los íconos de línea en botones, menús y etiquetas normales. */
    public static Color icono() {
        return oscuro() ? new Color(0xC3CAD2) : new Color(0x3E4A56);
    }

    /** Mezcla a con b: 0 = a, 1 = b. */
    public static Color mezcla(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    public static double luminancia(Color c) {
        double[] v = {c.getRed() / 255.0, c.getGreen() / 255.0, c.getBlue() / 255.0};
        for (int i = 0; i < 3; i++) {
            v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        }
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    /** Contraste WCAG entre dos colores (1 a 21). */
    public static double contraste(Color a, Color b) {
        double x = luminancia(a) + 0.05;
        double y = luminancia(b) + 0.05;
        return Math.max(x, y) / Math.min(x, y);
    }

    // ------------------------------------------------------------------ íconos

    /** Ícono de línea con el color del tema; null si no existe. */
    public static Icon icono(String nombre, int tam) {
        if (nombre == null || !existe(nombre)) {
            return null;
        }
        return CACHE.computeIfAbsent(nombre + "@" + tam,
                k -> new FlatSVGIcon("Iconos/linea/" + nombre + ".svg", tam, tam, Estilo.class.getClassLoader())
                        .setColorFilter(FILTRO));
    }

    private static boolean existe(String nombre) {
        return EXISTE.computeIfAbsent(nombre, n -> Estilo.class.getResource("/Iconos/linea/" + n + ".svg") != null);
    }

    private static Color colorIcono(Component c) {
        if (c instanceof JComponent j) {
            Object rol = j.getClientProperty(ROL);
            if ("primario".equals(rol) && c instanceof AbstractButton) {
                return Color.WHITE;
            }
            if ("peligro".equals(rol)) {
                return peligro();
            }
            if (c instanceof JLabel && !(c.getForeground() instanceof UIResource)) {
                return c.getForeground();
            }
        }
        return icono();
    }

    /** Nombre del ícono de línea que corresponde a un ícono clásico (/Iconos/edit32.png → edit). */
    static String nombreLinea(JComponent c, Icon original) {
        Object n = c.getClientProperty(ICONO_LINEA);
        if (n instanceof String s) {
            return s;
        }
        if (original instanceof ImageIcon ii && ii.getDescription() != null && original.getIconWidth() <= 48) {
            Matcher m = PNG.matcher(ii.getDescription());
            if (m.matches()) {
                return m.group(1).toLowerCase();
            }
        }
        return null;
    }

    private static int tamano(JComponent c, Icon original) {
        if (c instanceof JMenu m && m.getParent() instanceof JMenuBar) {
            return 20;
        }
        if (c instanceof JMenuItem) {
            return 16;
        }
        int h = original == null ? 16 : original.getIconHeight();
        return h <= 20 ? 16 : h <= 28 ? 20 : 24;
    }

    // ------------------------------------------------------------------ recorrido

    private static void alMostrar(Component c) {
        if (c instanceof Window w) {
            arbol(w, false);
            crecerSiHaceFalta(w);
        } else if (c instanceof JComponent j && j.getClientProperty(HECHO) == null
                && !(c.getParent() instanceof CellRendererPane)) {
            arbol(j, false);
            if (c.getParent() != null && !(c instanceof JInternalFrame)) {
                c.getParent().revalidate();
            }
        }
    }

    /**
     * Los diálogos de NetBeans se dimensionan con pack() antes de recibir el estilo; si este agranda
     * botones o textos, el contenido quedaba recortado. Solo se agranda, nunca se reduce.
     */
    private static void crecerSiHaceFalta(Window w) {
        if (!(w instanceof javax.swing.JDialog) || (w instanceof javax.swing.JDialog d && d.getRootPane() == null)) {
            return;
        }
        java.awt.Dimension pref = w.getPreferredSize();
        if (pref.width > w.getWidth() || pref.height > w.getHeight()) {
            java.awt.Rectangle b = w.getBounds();
            w.setSize(Math.max(pref.width, b.width), Math.max(pref.height, b.height));
            if (w.getOwner() != null && w.isShowing()) {
                w.setLocation(b.x + (b.width - w.getWidth()) / 2, b.y + (b.height - w.getHeight()) / 2);
            }
            w.validate();
        }
    }

    private static void arbol(Component c, boolean forzar) {
        if (c instanceof JComponent j) {
            if (Boolean.TRUE.equals(j.getClientProperty(EXCLUIR))) {
                return;
            }
            if (!forzar && j.getClientProperty(HECHO) != null) {
                return;
            }
            try {
                aplicar(j);
            } catch (RuntimeException ex) {
                // El estilo nunca debe impedir que una pantalla se abra.
            }
            j.putClientProperty(HECHO, Boolean.TRUE);
        }
        if (c instanceof JMenu m) {
            for (Component h : m.getMenuComponents()) {
                arbol(h, forzar);
            }
        }
        if (c instanceof JDesktopPane d) {
            for (JInternalFrame f : d.getAllFrames()) {
                if (f.getParent() != d) {
                    arbol(f, forzar);
                }
            }
        }
        if (c instanceof Container k) {
            for (Component h : k.getComponents()) {
                if (!(h instanceof CellRendererPane)) {
                    arbol(h, forzar);
                }
            }
        }
    }

    /** Valores originales de un componente y los últimos que puso el estilo. */
    private static final class Datos {
        Font fuente;
        Color fondo;
        Color texto;
        Icon icono;
        Border borde;
        Font tituloFuente;
        Color tituloColor;
        int filaAlto;
        boolean primero = true;
        Font fuenteA;
        Color fondoA;
        Color textoA;
        Icon iconoA;
        Border bordeA;
    }

    private static Font propio(Font f) {
        return f == null || f instanceof UIResource ? null : f;
    }

    private static Color propio(Color c) {
        return c == null || c instanceof UIResource ? null : c;
    }

    private static void aplicar(JComponent c) {
        Datos d = (Datos) c.getClientProperty(DATOS);
        if (d == null) {
            d = new Datos();
            c.putClientProperty(DATOS, d);
        }
        // Lo que el programa cambió después del último ajuste pasa a ser el nuevo original.
        if (d.primero || c.getFont() != d.fuenteA) {
            d.fuente = c.isFontSet() ? propio(c.getFont()) : null;
        }
        if (d.primero || c.getBackground() != d.fondoA) {
            d.fondo = c.isBackgroundSet() ? propio(c.getBackground()) : null;
        }
        if (d.primero || c.getForeground() != d.textoA) {
            d.texto = c.isForegroundSet() ? propio(c.getForeground()) : null;
        }
        if (d.primero || c.getBorder() != d.bordeA) {
            d.borde = c.getBorder();
            if (d.borde instanceof TitledBorder t) {
                d.tituloFuente = propio(t.getTitleFont());
                d.tituloColor = propio(t.getTitleColor());
            }
        }
        Icon actual = c instanceof AbstractButton b ? b.getIcon() : c instanceof JLabel l ? l.getIcon()
                : c instanceof JInternalFrame f ? f.getFrameIcon() : null;
        if (d.primero || actual != d.iconoA) {
            d.icono = actual instanceof UIResource ? null : actual;
        }
        if (c instanceof JTable t && d.primero) {
            d.filaAlto = t.getRowHeight();
        }
        d.primero = false;

        fuente(c, d);
        if (c.getClass().getName().startsWith("javax.swing.")) {
            colores(c, d); // los componentes dibujados a medida manejan sus propios colores
        }
        if (c instanceof AbstractButton || c instanceof JLabel || c instanceof JInternalFrame) {
            iconos(c, d);
        }
        if (c instanceof JTable t) {
            tabla(t, d);
        }
        if (d.borde instanceof TitledBorder t) {
            if (d.tituloFuente != null) {
                t.setTitleFont(fuente(d.tituloFuente));
            }
            if (d.tituloColor != null) {
                t.setTitleColor(colorTexto(d.tituloColor, panel()));
            }
        }
        d.fuenteA = c.getFont();
        d.fondoA = c.getBackground();
        d.textoA = c.getForeground();
        d.bordeA = c.getBorder();
        d.iconoA = c instanceof AbstractButton b ? b.getIcon() : c instanceof JLabel l ? l.getIcon()
                : c instanceof JInternalFrame f ? f.getFrameIcon() : null;
    }

    // ------------------------------------------------------------------ tipografía

    static Font base() {
        Font f = UIManager.getFont("Label.font");
        return f == null ? new Font(Font.SANS_SERIF, Font.PLAIN, 13) : f;
    }

    /**
     * Fuente del sistema en lugar de Tahoma, Segoe UI…, con el mismo tamaño del formulario por la escala
     * elegida (así el texto cabe en el espacio que le dio el diseño original).
     */
    static Font fuente(Font f) {
        boolean sistema = FAMILIAS.contains(f.getName().toLowerCase()) || FAMILIAS.contains(f.getFamily().toLowerCase());
        float tam = Math.round(f.getSize2D() * escala);
        return sistema ? base().deriveFont(f.getStyle(), tam) : f.deriveFont(tam);
    }

    private static void fuente(JComponent c, Datos d) {
        if (c instanceof JMenu m && m.getParent() instanceof JMenuBar) {
            Font b = base();
            c.setFont(b.deriveFont(Font.PLAIN, b.getSize2D() + 1));
        } else if (c instanceof JTable) {
            Font b = base();
            boolean grande = d.fuente != null && d.fuente.getSize2D() >= 16;
            c.setFont(b.deriveFont(Font.PLAIN, grande ? Math.round(b.getSize2D() * 1.25f) : b.getSize2D()));
        } else if (d.fuente != null) {
            c.setFont(fuente(d.fuente));
        }
    }

    // ------------------------------------------------------------------ colores

    private enum Fondo { NORMAL, BANDA, ACENTO, SUAVE }

    private static Fondo clase(Color c) {
        int max = Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue()));
        int min = Math.min(c.getRed(), Math.min(c.getGreen(), c.getBlue()));
        if (max - min <= 16) {
            return max >= 232 ? Fondo.NORMAL : Fondo.BANDA;
        }
        if (min >= 190) {
            return Fondo.SUAVE;
        }
        if (c.getRed() == 88 && c.getGreen() == 166 && c.getBlue() == 137) {
            return Fondo.BANDA; // barras de acciones verdes de los formularios
        }
        return Fondo.ACENTO;
    }

    private static Color fondoEfectivo(Component c) {
        for (Component p = c.getParent(); p != null; p = p.getParent()) {
            if (p.isOpaque() || p instanceof Window) {
                return p.getBackground();
            }
        }
        return panel();
    }

    private static void colores(JComponent c, Datos d) {
        if (d.fondo != null) {
            Fondo clase = c instanceof JTextComponent || c instanceof AbstractButton ? Fondo.NORMAL : clase(d.fondo);
            switch (clase) {
                case NORMAL -> {
                    fondoDelTema(c);
                    restaurarBorde(c, d);
                }
                case BANDA -> {
                    c.setBackground(banda());
                    if (c instanceof JPanel || c instanceof JToolBar) {
                        bordeSimple(c, d, new BordeBanda());
                    }
                }
                case ACENTO -> {
                    c.setBackground(acento());
                    if (c instanceof JPanel) {
                        bordeSimple(c, d, new EmptyBorder(0, 0, 0, 0));
                    }
                }
                case SUAVE -> c.setBackground(mezcla(panel(), suaveDe(d.fondo), oscuro() ? 0.22f : 0.14f));
            }
        }
        Color fondo = c.isOpaque() ? c.getBackground() : fondoEfectivo(c);
        if (d.texto != null) {
            c.setForeground(colorTexto(d.texto, fondo));
        } else if (c instanceof JLabel || c instanceof javax.swing.JCheckBox || c instanceof javax.swing.JRadioButton) {
            // Texto del tema sobre una banda de acento: pasa a blanco para que se lea.
            boolean blanco = fondo != null && contraste(texto(), fondo) < 4.5
                    && contraste(Color.WHITE, fondo) > contraste(texto(), fondo);
            if (blanco) {
                c.setForeground(Color.WHITE);
            } else if (Color.WHITE.equals(c.getForeground()) && !(c.getForeground() instanceof UIResource)) {
                textoDelTema(c);
            }
        }
        if (c instanceof JTextComponent && (d.borde instanceof LineBorder || c.getBorder() instanceof LineBorder)) {
            c.setBorder(UIManager.getBorder(c instanceof javax.swing.JTextArea || c instanceof javax.swing.JEditorPane
                    ? "TextArea.border" : "TextField.border"));
        }
    }

    /** Clave de UIManager del componente: "Button", "TextField", "Label"… */
    private static String clave(JComponent c) {
        String id = c.getUIClassID();
        return id.endsWith("UI") ? id.substring(0, id.length() - 2) : id;
    }

    /**
     * Vuelve al fondo del tema. No basta con setBackground(null): Swing heredaría el color del panel
     * padre y FlatLaf lo tomaría como un color propio del componente.
     */
    private static void fondoDelTema(JComponent c) {
        Color ui = UIManager.getColor(clave(c) + ".background");
        c.setBackground(ui != null ? ui : null);
    }

    private static void textoDelTema(JComponent c) {
        Color ui = UIManager.getColor(clave(c) + ".foreground");
        c.setForeground(ui != null ? ui : null);
    }

    private static Color suaveDe(Color c) {
        if (c.getGreen() > c.getRed() + 30 && c.getGreen() >= c.getBlue()) {
            return exito();
        }
        if (c.getRed() > c.getBlue() + 30) {
            return c.getGreen() > 170 ? advertencia() : peligro();
        }
        return acento();
    }

    /** Color de texto del tema según la intención del color original (rojo = peligro, etc.). */
    static Color colorTexto(Color c, Color fondo) {
        int r = c.getRed();
        int g = c.getGreen();
        int b = c.getBlue();
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        Color nuevo;
        if (max - min <= 30) {
            if (max >= 235) {
                nuevo = Color.WHITE;
            } else if (max >= 85 && max <= 170) {
                nuevo = textoSecundario();
            } else {
                nuevo = texto();
            }
        } else if (r > g + 50 && r > b + 50) {
            nuevo = g >= 70 ? advertencia() : peligro();
        } else if (g > r + 40 && g > b + 25) {
            nuevo = exito();
        } else {
            nuevo = acentoTexto();
        }
        if (fondo != null && contraste(nuevo, fondo) < 3.0) {
            nuevo = contraste(Color.WHITE, fondo) >= contraste(texto(), fondo) ? Color.WHITE : texto();
        }
        return nuevo;
    }

    private static void bordeSimple(JComponent c, Datos d, Border nuevo) {
        Border b = d.borde;
        if (b == null || b instanceof UIResource || b instanceof LineBorder || b instanceof EmptyBorder
                || b instanceof javax.swing.border.BevelBorder || b instanceof javax.swing.border.EtchedBorder) {
            c.setBorder(nuevo);
        }
    }

    private static void restaurarBorde(JComponent c, Datos d) {
        if (c.getBorder() instanceof BordeBanda) {
            c.setBorder(d.borde);
        }
    }

    /** Línea fina del lado que da al contenido (abajo en barras superiores, arriba en las inferiores). */
    static final class BordeBanda implements Border {
        @Override
        public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            g.setColor(linea());
            boolean vertical = h > w * 1.5;
            if (vertical) {
                g.fillRect(c.getX() <= 2 ? x + w - 1 : x, y, 1, h);
            } else {
                g.fillRect(x, c.getY() <= 2 ? y + h - 1 : y, w, 1);
            }
        }

        @Override
        public Insets getBorderInsets(Component c) {
            return new Insets(0, 0, 0, 0);
        }

        @Override
        public boolean isBorderOpaque() {
            return false;
        }
    }

    // ------------------------------------------------------------------ íconos y botones

    private static void iconos(JComponent c, Datos d) {
        String nombre = nombreLinea(c, d.icono);
        boolean hayTexto = c instanceof AbstractButton b ? b.getText() != null && !b.getText().isBlank()
                : c instanceof JLabel l && l.getText() != null && !l.getText().isBlank();
        Icon linea = icono(nombre, tamano(c, d.icono));
        Icon nuevo = switch (iconos) {
            case MINIMALISTAS -> linea != null ? linea : d.icono;
            case CLASICOS -> d.icono;
            // Sin íconos: un ícono vacío del mismo alto para que los botones no cambien de tamaño.
            case NINGUNO -> hayTexto ? (c instanceof AbstractButton && d.icono != null && !(c instanceof JMenuItem)
                    ? new Vacio(tamano(c, d.icono)) : null) : linea != null ? linea : d.icono;
        };
        if (c instanceof AbstractButton b) {
            if (nombre != null && c.getClientProperty(ROL) == null) {
                if (PELIGRO.contains(nombre)) {
                    c.putClientProperty(ROL, "peligro");
                } else if (PRIMARIOS.contains(nombre) && b instanceof JButton) {
                    c.putClientProperty(ROL, "primario");
                }
            }
            if (b.getIcon() != nuevo) {
                b.setIcon(nuevo);
            }
            if (b instanceof JButton && "primario".equals(c.getClientProperty(ROL))) {
                // Primero el fondo y texto del tema; el estilo los reemplaza por el acento al aplicarse.
                textoDelTema(c);
                fondoDelTema(c);
                b.putClientProperty("FlatLaf.style", null);
                b.putClientProperty("FlatLaf.style", primario());
            }
        } else if (c instanceof JLabel l) {
            if (l.getIcon() != nuevo) {
                l.setIcon(nuevo);
            }
        } else if (c instanceof JInternalFrame f && d.icono != null) {
            Icon marco = switch (iconos) {
                case MINIMALISTAS -> linea != null ? linea : d.icono;
                case CLASICOS -> d.icono;
                case NINGUNO -> null;
            };
            if (f.getFrameIcon() != marco) {
                f.setFrameIcon(marco);
            }
        }
    }

    private static String hex(Color c) {
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    /** Estilo FlatLaf del botón principal: relleno con el acento y texto blanco. */
    static String primario() {
        Color a = acento();
        return "background: " + hex(a) + "; foreground: #ffffff; borderColor: " + hex(a)
                + "; focusedBorderColor: " + hex(mezcla(a, Color.WHITE, 0.45f))
                + "; hoverBackground: " + hex(mezcla(a, Color.BLACK, 0.12f))
                + "; pressedBackground: " + hex(mezcla(a, Color.BLACK, 0.22f))
                + "; focusedBackground: " + hex(a) + "; hoverBorderColor: " + hex(mezcla(a, Color.BLACK, 0.12f))
                // Si además es el botón predeterminado (Enter), FlatLaf usa estas claves.
                + "; default.background: " + hex(a) + "; default.foreground: #ffffff; default.borderColor: " + hex(a)
                + "; default.focusedBorderColor: " + hex(mezcla(a, Color.WHITE, 0.45f))
                + "; default.hoverBackground: " + hex(mezcla(a, Color.BLACK, 0.12f))
                + "; default.pressedBackground: " + hex(mezcla(a, Color.BLACK, 0.22f))
                + "; default.focusedBackground: " + hex(a)
                + "; disabledBackground: " + hex(mezcla(a, panel(), 0.55f)) + "; disabledText: #f0f0f0; font: bold";
    }

    /** Ícono invisible: conserva el alto del botón en el modo «Sin íconos». */
    static final class Vacio implements Icon {
        private final int alto;

        Vacio(int alto) {
            this.alto = alto;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
        }

        @Override
        public int getIconWidth() {
            return 0;
        }

        @Override
        public int getIconHeight() {
            return alto;
        }
    }

    // ------------------------------------------------------------------ tablas

    private static void tabla(JTable t, Datos d) {
        int alto = t.getFontMetrics(t.getFont()).getHeight() + 12;
        t.setRowHeight(d.filaAlto > alto + 12 ? d.filaAlto : alto);
        t.setShowVerticalLines(false);
        t.setShowHorizontalLines(true);
        t.setIntercellSpacing(new java.awt.Dimension(0, 1));
        t.setFillsViewportHeight(true);
        // Selección y cuadrícula del tema (los formularios traían grises y azules fijos).
        if (!(t.getSelectionBackground() instanceof UIResource)) {
            t.setSelectionBackground(UIManager.getColor("Table.selectionBackground"));
            t.setSelectionForeground(UIManager.getColor("Table.selectionForeground"));
        }
        if (!(t.getGridColor() instanceof UIResource)) {
            t.setGridColor(UIManager.getColor("Table.gridColor"));
        }
    }

    /** Aplica el estilo ya mismo a un componente creado por código (útil en diálogos armados al vuelo). */
    public static void ahora(Component c) {
        SwingUtilities.invokeLater(() -> arbol(c, true));
    }
}
