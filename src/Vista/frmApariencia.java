package Vista;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.extras.FlatAnimatedLafChange;
import configuracion.Apariencia;
import configuracion.Terminal;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/**
 * Inicio > Apariencia: tema claro u oscuro, íconos minimalistas, clásicos o sin íconos, y tamaño del
 * texto. Cada cambio se ve al instante en toda la aplicación; «Aceptar» lo guarda para este equipo
 * (Terminal.properties) y «Cancelar» vuelve a como estaba.
 */
public class frmApariencia extends JDialog {

    final JRadioButton rbClaro = radio("rbClaro", "Claro", "Fondo claro, ideal para locales iluminados");
    final JRadioButton rbOscuro = radio("rbOscuro", "Oscuro", "Fondo oscuro, descansa la vista en turnos largos");
    final JRadioButton rbMinimalistas = radio("rbMinimalistas", "Minimalistas", "Íconos de línea de un solo color");
    final JRadioButton rbClasicos = radio("rbClasicos", "Clásicos", "Los íconos de colores de siempre");
    final JRadioButton rbSinIconos = radio("rbSinIconos", "Sin íconos", "Solo texto en botones y menús");
    final JRadioButton rbNormal = radio("rbNormal", "Normal", null);
    final JRadioButton rbGrande = radio("rbGrande", "Grande", null);
    final JRadioButton rbMuyGrande = radio("rbMuyGrande", "Muy grande", null);
    final JButton btnAceptar = new JButton("Aceptar");
    final JButton btnCancelar = new JButton("Cancelar");
    final JButton btnRestablecer = new JButton("Restablecer");

    private final String temaInicial;
    private final Estilo.Iconos iconosIniciales;
    private final int textoInicial;
    private String temaActual;
    private int textoActual;
    private boolean cargando = true;

    public frmApariencia(Window dueno) {
        super(dueno, "Apariencia", ModalityType.APPLICATION_MODAL);
        setName("dlgApariencia");
        temaInicial = Apariencia.esOscuro(Terminal.getTema()) ? "oscuro" : "claro";
        iconosIniciales = Estilo.getIconos();
        textoInicial = Terminal.getTamanoTexto();
        temaActual = temaInicial;
        textoActual = textoInicial;

        JPanel opciones = new JPanel(new GridBagLayout());
        opciones.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        int fila = 0;
        fila = grupo(opciones, fila, "Tema", rbClaro, rbOscuro);
        fila = grupo(opciones, fila, "Íconos", rbMinimalistas, rbClasicos, rbSinIconos);
        fila = grupo(opciones, fila, "Tamaño del texto", rbNormal, rbGrande, rbMuyGrande);

        JLabel tituloVista = new JLabel("Vista previa");
        tituloVista.putClientProperty("FlatLaf.styleClass", "h4");
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = fila++;
        g.gridwidth = 2;
        g.anchor = GridBagConstraints.WEST;
        g.insets = new Insets(14, 0, 6, 0);
        opciones.add(tituloVista, g);
        g.gridy = fila;
        g.fill = GridBagConstraints.BOTH;
        g.weightx = 1;
        g.weighty = 1;
        g.insets = new Insets(0, 0, 0, 0);
        opciones.add(vistaPrevia(), g);

        JPanel pie = new JPanel(new BorderLayout());
        pie.setBorder(BorderFactory.createEmptyBorder(8, 20, 16, 20));
        JPanel izquierda = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        izquierda.add(btnRestablecer);
        JPanel derecha = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        derecha.add(btnCancelar);
        derecha.add(btnAceptar);
        pie.add(izquierda, BorderLayout.WEST);
        pie.add(derecha, BorderLayout.EAST);
        btnAceptar.setName("btnAceptar");
        btnCancelar.setName("btnCancelar");
        btnRestablecer.setName("btnRestablecer");
        btnAceptar.putClientProperty(Estilo.ROL, "primario");
        btnRestablecer.setToolTipText("Tema claro, íconos minimalistas y texto normal");

        add(opciones, BorderLayout.CENTER);
        add(pie, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(btnAceptar);
        Atajos.tecla(getRootPane(), "ESCAPE", this::cancelar);

        (temaInicial.equals("oscuro") ? rbOscuro : rbClaro).setSelected(true);
        (iconosIniciales == Estilo.Iconos.CLASICOS ? rbClasicos
                : iconosIniciales == Estilo.Iconos.NINGUNO ? rbSinIconos : rbMinimalistas).setSelected(true);
        (textoInicial >= 130 ? rbMuyGrande : textoInicial >= 115 ? rbGrande : rbNormal).setSelected(true);
        cargando = false;

        for (JRadioButton r : new JRadioButton[]{rbClaro, rbOscuro, rbMinimalistas, rbClasicos, rbSinIconos,
            rbNormal, rbGrande, rbMuyGrande}) {
            r.addActionListener(e -> probar());
        }
        btnAceptar.addActionListener(e -> aceptar());
        btnCancelar.addActionListener(e -> cancelar());
        btnRestablecer.addActionListener(e -> {
            cargando = true;
            rbClaro.setSelected(true);
            rbMinimalistas.setSelected(true);
            rbNormal.setSelected(true);
            cargando = false;
            probar();
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                cancelar();
            }
        });
        setMinimumSize(new Dimension(560, 0));
        pack();
        setLocationRelativeTo(dueno);
    }

    /** Abre la pantalla (Inicio > Apariencia). */
    public static void mostrar(Window dueno) {
        new frmApariencia(dueno).setVisible(true);
    }

    private static JRadioButton radio(String nombre, String texto, String ayuda) {
        JRadioButton r = new JRadioButton(texto);
        r.setName(nombre);
        if (ayuda != null) {
            r.setToolTipText(ayuda);
        }
        return r;
    }

    private static int grupo(JPanel p, int fila, String titulo, JRadioButton... opciones) {
        JLabel l = new JLabel(titulo);
        l.putClientProperty("FlatLaf.styleClass", "h4");
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = fila;
        g.anchor = GridBagConstraints.NORTHWEST;
        g.insets = new Insets(fila == 0 ? 0 : 12, 0, 0, 24);
        p.add(l, g);
        JPanel fila2 = new JPanel();
        fila2.setLayout(new BoxLayout(fila2, BoxLayout.Y_AXIS));
        ButtonGroup bg = new ButtonGroup();
        for (JRadioButton r : opciones) {
            bg.add(r);
            JPanel item = new JPanel(new BorderLayout());
            item.add(r, BorderLayout.NORTH);
            if (r.getToolTipText() != null) {
                JLabel ayuda = new JLabel(r.getToolTipText());
                ayuda.putClientProperty("FlatLaf.styleClass", "small");
                ayuda.putClientProperty("FlatLaf.style", "foreground: $Label.disabledForeground");
                ayuda.setBorder(BorderFactory.createEmptyBorder(0, 26, 4, 0));
                item.add(ayuda, BorderLayout.CENTER);
            }
            item.setAlignmentX(LEFT_ALIGNMENT);
            fila2.add(item);
        }
        g.gridx = 1;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        p.add(fila2, g);
        return fila + 1;
    }

    /** Una barra de botones y una tabla de muestra con el estilo elegido. */
    private JComponent vistaPrevia() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(new javax.swing.border.AbstractBorder() {
            @Override
            public void paintBorder(java.awt.Component c, java.awt.Graphics g, int x, int y, int w, int h) {
                g.setColor(Estilo.linea()); // se recalcula al cambiar de tema
                g.drawRect(x, y, w - 1, h - 1);
            }

            @Override
            public Insets getBorderInsets(java.awt.Component c) {
                return new Insets(1, 1, 1, 1);
            }
        });
        JToolBar barra = new JToolBar();
        barra.setFloatable(false);
        barra.setBackground(new java.awt.Color(153, 153, 153)); // como las barras de los formularios
        barra.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        barra.add(boton("Nuevo", "add32.png"));
        barra.add(Box.createHorizontalStrut(6));
        barra.add(boton("Editar", "edit32.png"));
        barra.add(Box.createHorizontalStrut(6));
        barra.add(boton("Borrar", "delete32.png"));
        barra.add(Box.createHorizontalGlue());
        barra.add(boton("Guardar", "save24.png"));
        p.add(barra, BorderLayout.NORTH);
        DefaultTableModel m = new DefaultTableModel(new Object[][]{
            {"A0001", "Acetaminofén 500 mg", "24", "$0.50"},
            {"I0001", "Ibuprofeno 400 mg", "63", "$2.55"},
            {"L0003", "Loratadina 10 mg", "8", "$1.25"}}, new String[]{"Código", "Producto", "Existencia", "Precio"}) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
        JTable t = new JTable(m);
        t.setName("tblMuestra");
        t.setRowSelectionInterval(1, 1);
        JScrollPane sp = new JScrollPane(t);
        sp.setPreferredSize(new Dimension(480, 140));
        sp.setBorder(BorderFactory.createEmptyBorder());
        p.add(sp, BorderLayout.CENTER);
        return p;
    }

    private static JButton boton(String texto, String icono) {
        JButton b = new JButton(texto, new ImageIcon(frmApariencia.class.getResource("/Iconos/" + icono)));
        b.setFocusable(false);
        return b;
    }

    private String temaElegido() {
        return rbOscuro.isSelected() ? "oscuro" : "claro";
    }

    private Estilo.Iconos iconosElegidos() {
        return rbClasicos.isSelected() ? Estilo.Iconos.CLASICOS
                : rbSinIconos.isSelected() ? Estilo.Iconos.NINGUNO : Estilo.Iconos.MINIMALISTAS;
    }

    private int textoElegido() {
        return rbMuyGrande.isSelected() ? 130 : rbGrande.isSelected() ? 115 : 100;
    }

    /** Muestra la elección en toda la aplicación, sin guardarla todavía. */
    void probar() {
        if (!cargando) {
            aplicar(temaElegido(), iconosElegidos(), textoElegido());
        }
    }

    private void aplicar(String tema, Estilo.Iconos iconos, int texto) {
        if (!tema.equals(temaActual) || texto != textoActual) {
            boolean animar = isShowing();
            if (animar) {
                FlatAnimatedLafChange.showSnapshot();
            }
            Apariencia.aplicar(tema, texto);
            Estilo.setTamanoTexto(texto);
            FlatLaf.updateUI();
            Estilo.setIconos(iconos);
            temaActual = tema;
            textoActual = texto;
            if (animar) {
                FlatAnimatedLafChange.hideSnapshotWithAnimation();
            }
            SwingUtilities.invokeLater(() -> {
                setMinimumSize(new Dimension(560, 0));
                pack();
            });
        } else {
            Estilo.setIconos(iconos);
        }
    }

    void aceptar() {
        Terminal.setTema(temaElegido());
        Terminal.setIconos(iconosElegidos().name());
        Terminal.setTamanoTexto(textoElegido());
        dispose();
    }

    void cancelar() {
        aplicar(temaInicial, iconosIniciales, textoInicial);
        dispose();
    }
}
