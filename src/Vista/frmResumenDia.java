package Vista;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JInternalFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.UIManager;
import modelo.Consulta;
import modelo.Errores;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Consultas > Resumen del Día: lo que hay que saber al empezar el turno. Ventas de hoy (contra
 * ayer), la caja abierta, las alertas de inventario, ventas en espera, pedido sugerido y recetas,
 * las ventas de los últimos 7 días y los productos más vendidos de hoy. Se abre al iniciar sesión
 * si el usuario tiene permiso.
 */
public class frmResumenDia extends JInternalFrame {

    private static final Locale ES = Locale.of("es", "SV");

    /** Acciones de las tarjetas (abrir la pantalla relacionada); null si no hay permiso. */
    public interface Acciones {
        void abrir(String pantalla);

        boolean permitido(String pantalla);
    }

    private final Acciones acciones;
    private final JPanel tarjetas = new JPanel(new GridLayout(2, 4, 10, 10));
    private final Grafico grafico = new Grafico();
    private final JTable top = Ui.tabla(new String[]{"Producto", "Cantidad", "Total"},
            new Class<?>[]{String.class, BigDecimal.class, BigDecimal.class});
    private final JLabel lblActualizado = new JLabel(" ");
    private JSONObject datos = new JSONObject();

    public frmResumenDia(Acciones acciones) {
        super("Resumen del día", true, true, true, true);
        this.acciones = acciones;
        setName("frmResumenDia");
        setFrameIcon(new javax.swing.ImageIcon(getClass().getResource("/Iconos/inventario16.png")));
        tarjetas.setName("pnlTarjetas");
        tarjetas.setOpaque(false);
        top.setName("tblTop");
        grafico.setName("grafico");
        lblActualizado.setName("lblActualizado");

        JPanel contenido = new JPanel(new BorderLayout(10, 10));
        contenido.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        contenido.add(tarjetas, BorderLayout.NORTH);

        JPanel abajo = new JPanel(new GridLayout(1, 2, 10, 0));
        abajo.setOpaque(false);
        abajo.add(seccion("Ventas de los últimos 7 días", grafico));
        JScrollPane sp = new JScrollPane(top);
        sp.setPreferredSize(new Dimension(380, 200));
        abajo.add(seccion("Lo más vendido hoy", sp));
        contenido.add(abajo, BorderLayout.CENTER);

        JPanel pie = new JPanel(new BorderLayout());
        pie.add(lblActualizado, BorderLayout.WEST);
        pie.add(Ui.fila(Ui.boton("Actualizar", "refresh16.png", e -> cargar())), BorderLayout.EAST);
        contenido.add(pie, BorderLayout.SOUTH);
        setContentPane(contenido);
        Atajos.tecla(getRootPane(), "F5", this::cargar);
        Atajos.tecla(getRootPane(), "ESCAPE", this::dispose);
        setSize(1040, 600);
        cargar();
    }

    private static JPanel seccion(String titulo, JComponent c) {
        JPanel p = new JPanel(new BorderLayout(0, 6));
        JLabel t = new JLabel(titulo);
        t.setFont(t.getFont().deriveFont(Font.BOLD, 14f));
        p.add(t, BorderLayout.NORTH);
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    public JSONObject getDatos() {
        return datos;
    }

    public void cargar() {
        try {
            int caja = configuracion.Terminal.getCaja();
            Object v = Consulta.valor("SELECT resumendia(?::int)::text", caja > 0 ? caja : null);
            datos = new JSONObject(v.toString());
        } catch (SQLException ex) {
            Errores.mostrar(this, ex);
            return;
        }
        tarjetas.removeAll();
        BigDecimal hoy = datos.getBigDecimal("hoy");
        BigDecimal ayer = datos.getBigDecimal("ayer");
        String comp;
        if (ayer.signum() == 0) {
            comp = "Ayer: " + Montos.formato(ayer);
        } else {
            BigDecimal pct = hoy.subtract(ayer).multiply(BigDecimal.valueOf(100)).divide(ayer, 0, java.math.RoundingMode.HALF_UP);
            comp = (pct.signum() >= 0 ? "▲ " : "▼ ") + pct.abs() + " % contra ayer (" + Montos.formato(ayer) + ")";
        }
        tarjeta("tjVentas", "Ventas de hoy", Montos.formato(hoy), comp, null, null);
        int anuladas = datos.getInt("anuladas");
        tarjeta("tjDocumentos", "Comprobantes de hoy", String.valueOf(datos.getInt("documentos")),
                (anuladas > 0 ? anuladas + " anulado(s) · " : "") + "Devuelto: " + Montos.formato(datos.getBigDecimal("devuelto")),
                null, null);
        if (datos.isNull("caja")) {
            String nombre = datos.isNull("nombrecaja") ? "Este equipo no tiene caja asignada" : datos.getString("nombrecaja");
            tarjeta("tjCaja", "Caja", "Cerrada", nombre, Estado.ADVERTENCIA, "caja");
        } else {
            JSONObject c = datos.getJSONObject("caja");
            LocalDateTime apertura = null;
            String ap = c.optString("apertura", "");
            if (ap.length() >= 16) {
                try {
                    apertura = LocalDateTime.parse(ap.substring(0, Math.min(19, ap.length())).replace(' ', 'T'));
                } catch (java.time.format.DateTimeParseException ex) {
                    apertura = null;
                }
            }
            tarjeta("tjCaja", c.optString("nombre", "Caja") + " (abierta)", Montos.formato(c.getBigDecimal("ventas")),
                    c.getInt("documentos") + " venta(s) · fondo " + Montos.formato(c.getBigDecimal("fondo"))
                    + (apertura == null ? "" : " · abierta " + apertura.format(DateTimeFormatter.ofPattern("hh:mm a", ES))),
                    Estado.BIEN, "caja");
        }
        JSONObject al = datos.optJSONObject("alertas");
        int vencidos = al == null ? 0 : al.optInt("Vencido"), agotados = al == null ? 0 : al.optInt("Agotado");
        int porVencer = al == null ? 0 : al.optInt("Por vencer"), bajo = al == null ? 0 : al.optInt("Bajo mínimo");
        int totalAlertas = vencidos + agotados + porVencer + bajo;
        tarjeta("tjAlertas", "Alertas de inventario", String.valueOf(totalAlertas),
                vencidos + " vencido(s) · " + agotados + " agotado(s) · " + porVencer + " por vencer · " + bajo + " bajo mínimo",
                vencidos + agotados > 0 ? Estado.CRITICO : totalAlertas > 0 ? Estado.ADVERTENCIA : Estado.BIEN, "alertas");
        int espera = datos.getInt("espera");
        tarjeta("tjEspera", "Ventas en espera", String.valueOf(espera),
                espera == 0 ? "Ninguna pendiente" : "Recupérelas en Ventas con F9",
                espera > 0 ? Estado.ADVERTENCIA : null, "ventas");
        int pedido = datos.getInt("pedido");
        tarjeta("tjPedido", "Pedido sugerido", String.valueOf(pedido),
                pedido == 0 ? "Nada que pedir" : "producto(s) para pedir al proveedor", pedido > 0 ? Estado.ADVERTENCIA : null, "pedido");
        tarjeta("tjRecetas", "Recetas de hoy", String.valueOf(datos.getInt("recetas")),
                "Ventas de productos con receta", null, "recetas");
        tarjeta("tjAtajos", "Vender", "Ctrl+Mayús+V", "F8 espera · F9 recuperar · F11 reimprimir", null, "ventas");
        tarjetas.revalidate();
        tarjetas.repaint();

        List<Object[]> dias = new ArrayList<>();
        JSONArray d = datos.optJSONArray("dias");
        for (int i = 0; d != null && i < d.length(); i++) {
            JSONObject o = d.getJSONObject(i);
            dias.add(new Object[]{LocalDate.parse(o.getString("dia").substring(0, 10)), o.getBigDecimal("total")});
        }
        grafico.setDatos(dias);

        Ui.modelo(top).setRowCount(0);
        JSONArray t = datos.optJSONArray("top");
        for (int i = 0; t != null && i < t.length(); i++) {
            JSONObject o = t.getJSONObject(i);
            Ui.modelo(top).addRow(new Object[]{o.getString("producto"), o.getBigDecimal("cantidad"), o.getBigDecimal("total")});
        }
        top.getColumnModel().getColumn(0).setPreferredWidth(240);
        lblActualizado.setText("Actualizado a las " + java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a", ES))
                + " · F5 para actualizar");
    }

    /** Estados reservados (con ícono y texto, nunca solo el color). */
    enum Estado {
        BIEN("✔", new Color(0x00, 0x8A, 0x17), new Color(0x0A, 0xAC, 0x23)),
        ADVERTENCIA("⚠", new Color(0xB4, 0x6A, 0x00), new Color(0xF2, 0xA6, 0x00)),
        CRITICO("✖", new Color(0xC6, 0x28, 0x28), new Color(0xEB, 0x62, 0x63));

        final String icono;
        final Color claro, oscuro;

        Estado(String icono, Color claro, Color oscuro) {
            this.icono = icono;
            this.claro = claro;
            this.oscuro = oscuro;
        }

        Color color() {
            return oscuro() ? oscuro : claro;
        }
    }

    static boolean oscuro() {
        Color f = UIManager.getColor("Panel.background");
        return f != null && (f.getRed() * 299 + f.getGreen() * 587 + f.getBlue() * 114) / 1000 < 128;
    }

    private void tarjeta(String nombre, String titulo, String valor, String detalle, Estado estado, String pantalla) {
        JPanel p = new JPanel(new BorderLayout(0, 2));
        p.setName(nombre);
        Color borde = estado != null ? estado.color() : UIManager.getColor("Component.borderColor");
        if (borde == null) {
            borde = Color.GRAY;
        }
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, estado != null ? 5 : 1, 1, 1, borde),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        JLabel t = new JLabel(titulo);
        t.setForeground(UIManager.getColor("Label.disabledForeground"));
        JLabel v = new JLabel((estado != null ? estado.icono + " " : "") + valor);
        v.setName(nombre + "Valor");
        v.setFont(v.getFont().deriveFont(Font.BOLD, 22f));
        JLabel det = new JLabel("<html>" + detalle + "</html>");
        det.setFont(det.getFont().deriveFont(11.5f));
        p.add(t, BorderLayout.NORTH);
        p.add(v, BorderLayout.CENTER);
        p.add(det, BorderLayout.SOUTH);
        if (pantalla != null && acciones != null && acciones.permitido(pantalla)) {
            p.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            p.setToolTipText("Clic para abrir");
            p.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    acciones.abrir(pantalla);
                }
            });
        }
        tarjetas.add(p);
    }

    /** Barras de los últimos 7 días: una serie, un eje, el total de hoy rotulado; tooltip por barra. */
    static class Grafico extends JComponent {
        private List<Object[]> datos = List.of();
        private final List<java.awt.Rectangle> zonas = new ArrayList<>();

        Grafico() {
            setPreferredSize(new Dimension(420, 220));
            setMinimumSize(new Dimension(260, 170));
            setToolTipText("");
        }

        void setDatos(List<Object[]> d) {
            datos = d;
            repaint();
        }

        List<Object[]> getDatos() {
            return datos;
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            for (int i = 0; i < zonas.size() && i < datos.size(); i++) {
                if (zonas.get(i).contains(e.getPoint())) {
                    LocalDate dia = (LocalDate) datos.get(i)[0];
                    return dia.getDayOfWeek().getDisplayName(TextStyle.FULL, ES) + " " + dia.format(Ui.FECHA)
                            + ": " + Montos.formato((BigDecimal) datos.get(i)[1]);
                }
            }
            return null;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            boolean osc = oscuro();
            Color texto = UIManager.getColor("Label.foreground");
            Color secundario = osc ? new Color(0x9C, 0x9C, 0x9C) : new Color(0x66, 0x66, 0x66);
            Color reja = osc ? new Color(0x3A, 0x3A, 0x3A) : new Color(0xE6, 0xE6, 0xE6);
            Color serie = osc ? new Color(0x33, 0x8C, 0xED) : new Color(0x25, 0x7D, 0xE0);
            g.setFont(getFont().deriveFont(11f));
            FontMetrics fm = g.getFontMetrics();
            zonas.clear();
            int n = datos.size();
            if (n == 0) {
                g.dispose();
                return;
            }
            BigDecimal max = BigDecimal.ZERO;
            for (Object[] d : datos) {
                max = max.max((BigDecimal) d[1]);
            }
            double tope = escala(max.doubleValue());
            int arriba = fm.getHeight() + 6, abajo = fm.getHeight() * 2 + 6, der = 8;
            int alto = getHeight() - arriba - abajo;
            int lineas = divisiones(tope, Math.max(1, alto / (fm.getHeight() + 6)));
            int izq = 0;
            for (int i = 0; i <= lineas; i++) {
                izq = Math.max(izq, fm.stringWidth(eje(tope * i / lineas)));
            }
            izq += 10;
            int ancho = getWidth() - izq - der;
            if (ancho <= 0 || alto <= 0) {
                g.dispose();
                return;
            }
            int base = arriba + alto;
            // Reja recesiva: pocas líneas en valores redondos, sin que los rótulos se encimen.
            for (int i = 0; i <= lineas; i++) {
                int y = base - (int) Math.round(alto * i / (double) lineas);
                g.setColor(reja);
                g.drawLine(izq, y, izq + ancho, y);
                g.setColor(secundario);
                String et = eje(tope * i / lineas);
                g.drawString(et, izq - 6 - fm.stringWidth(et), y + fm.getAscent() / 2 - 1);
            }
            double paso = ancho / (double) n;
            int barra = (int) Math.max(8, Math.min(paso * 0.55, 46));
            for (int i = 0; i < n; i++) {
                LocalDate dia = (LocalDate) datos.get(i)[0];
                double v = ((BigDecimal) datos.get(i)[1]).doubleValue();
                int h = tope <= 0 ? 0 : (int) Math.round(alto * v / tope);
                int x = izq + (int) Math.round(paso * i + (paso - barra) / 2);
                if (h > 0) {
                    g.setColor(serie);
                    g.fill(barraRedondeada(x, base - h, barra, h, Math.min(4, h)));
                }
                zonas.add(new java.awt.Rectangle(izq + (int) (paso * i), arriba, (int) paso, alto));
                g.setColor(i == n - 1 ? texto : secundario);
                String d1 = i == n - 1 ? "Hoy" : dia.getDayOfWeek().getDisplayName(TextStyle.SHORT, ES);
                String d2 = dia.format(DateTimeFormatter.ofPattern("dd/MM"));
                int cx = izq + (int) Math.round(paso * i + paso / 2);
                g.drawString(d1, cx - fm.stringWidth(d1) / 2, base + fm.getAscent() + 4);
                g.setColor(secundario);
                g.drawString(d2, cx - fm.stringWidth(d2) / 2, base + fm.getAscent() + fm.getHeight() + 4);
                if (i == n - 1) {
                    // Rótulo directo solo para hoy.
                    String et = Montos.formato((BigDecimal) datos.get(i)[1]);
                    g.setColor(texto);
                    g.setFont(g.getFont().deriveFont(Font.BOLD));
                    g.drawString(et, Math.min(cx - g.getFontMetrics().stringWidth(et) / 2, getWidth() - der - g.getFontMetrics().stringWidth(et)),
                            base - h - 5);
                    g.setFont(getFont().deriveFont(11f));
                }
            }
            g.setColor(secundario);
            g.setStroke(new BasicStroke(1f));
            g.drawLine(izq, base, izq + ancho, base);
            g.dispose();
        }

        /** Rótulo del eje sin centavos cuando el valor es entero ($250, $2.50). */
        static String eje(double v) {
            BigDecimal b = BigDecimal.valueOf(v).setScale(2, java.math.RoundingMode.HALF_UP);
            return b.stripTrailingZeros().scale() <= 0 ? "$" + String.format(java.util.Locale.US, "%,d", b.longValue()) : Montos.formato(b);
        }

        /** Cuántas divisiones (4, 5, 2 o 1) dan pasos redondos sin pasar de las que caben. */
        static int divisiones(double tope, int caben) {
            for (int n : new int[]{4, 5, 2}) {
                if (n <= caben) {
                    double paso = tope / n;
                    double m = paso / Math.pow(10, Math.floor(Math.log10(paso)));
                    for (double r : new double[]{1, 2, 2.5, 5, 10}) {
                        if (Math.abs(m - r) < 1e-9) {
                            return n;
                        }
                    }
                }
            }
            return 1;
        }

        /** Tope redondo del eje (1, 2, 2.5 o 5 por potencia de 10). */
        static double escala(double max) {
            if (max <= 0) {
                return 100;
            }
            double p = Math.pow(10, Math.floor(Math.log10(max)));
            for (double m : new double[]{1, 2, 2.5, 5, 10}) {
                if (m * p >= max) {
                    return m * p;
                }
            }
            return 10 * p;
        }

        /** Barra con las esquinas superiores redondeadas y la base recta sobre el eje. */
        static Path2D barraRedondeada(int x, int y, int w, int h, int r) {
            Path2D p = new Path2D.Double();
            p.moveTo(x, y + h);
            p.lineTo(x, y + r);
            p.quadTo(x, y, x + r, y);
            p.lineTo(x + w - r, y);
            p.quadTo(x + w, y, x + w, y + r);
            p.lineTo(x + w, y + h);
            p.closePath();
            return p;
        }
    }
}
